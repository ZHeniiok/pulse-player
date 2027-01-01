package com.pulse.player.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.pulse.player.data.Track
import com.pulse.player.data.TrackSource
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.playerLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class PlaybackState(
    val currentTrackId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val isConnected: Boolean = false,
    val queueIds: List<String> = emptyList()
)

@Serializable
internal data class PersistedQueueSnapshot(
    val queueIds: List<String> = emptyList(),
    val currentTrackId: String? = null,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF
) {
    fun withoutTrack(removedTrackId: String): PersistedQueueSnapshot? {
        if (queueIds.none { it == removedTrackId }) return this
        val currentIdx = queueIds.indexOf(currentTrackId)
        val removal = QueueRemovalPlanner.planRemoval(
            queueIds = queueIds,
            currentIndex = currentIdx,
            removedTrackId = removedTrackId,
            wasPlaying = false
        )
        if (removal.clearQueue || removal.remainingQueueIds.isEmpty()) return null
        val nextPosition = if (removal.removedCurrentItem) 0L else positionMs.coerceAtLeast(0L)
        return copy(
            queueIds = removal.remainingQueueIds,
            currentTrackId = removal.nextCurrentTrackId,
            positionMs = nextPosition
        )
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun encode(snapshot: PersistedQueueSnapshot): String = json.encodeToString(snapshot)

        fun decode(raw: String?): PersistedQueueSnapshot? {
            if (raw.isNullOrBlank()) return null
            return runCatching { json.decodeFromString<PersistedQueueSnapshot>(raw) }.getOrNull()
        }
    }
}

internal data class PendingPlayRequest(
    val track: Track,
    val playlist: List<Track>,
    val token: Long
)

internal class PlayRequestGate {
    private val counter = AtomicLong(0L)

    fun nextToken(): Long = counter.incrementAndGet()

    fun isLatest(token: Long): Boolean = counter.get() == token
}

internal class QueueSessionCoordinator {
    val requestGate = PlayRequestGate()

    var hasUserSelection: Boolean = false
        private set

    private var pendingPlay: PendingPlayRequest? = null

    fun beginPlayRequest(): Long {
        hasUserSelection = true
        return requestGate.nextToken()
    }

    fun enqueuePendingPlay(track: Track, playlist: List<Track>): PendingPlayRequest {
        val token = beginPlayRequest()
        val effectiveList = if (playlist.isEmpty()) listOf(track) else playlist
        val request = PendingPlayRequest(track = track, playlist = effectiveList, token = token)
        pendingPlay = request
        return request
    }

    fun clearPendingPlayIfToken(token: Long) {
        if (pendingPlay?.token == token) {
            pendingPlay = null
        }
    }

    fun consumePendingPlay(): PendingPlayRequest? {
        val current = pendingPlay
        pendingPlay = null
        return current
    }

    fun peekPendingPlay(): PendingPlayRequest? = pendingPlay

    fun removeTrackFromPending(trackId: String) {
        val current = pendingPlay ?: return
        if (current.playlist.none { it.id == trackId } && current.track.id != trackId) return
        val ids = current.playlist.map { it.id }
        val currentIdx = ids.indexOf(current.track.id).coerceAtLeast(0)
        val plan = QueueRemovalPlanner.planRemoval(
            queueIds = ids,
            currentIndex = currentIdx,
            removedTrackId = trackId,
            wasPlaying = true
        )
        val remaining = current.playlist.filterNot { it.id == trackId }
        if (plan.clearQueue || remaining.isEmpty()) {
            pendingPlay = null
            requestGate.nextToken()
            return
        }
        val nextTrack = remaining.firstOrNull { it.id == plan.nextCurrentTrackId } ?: remaining.first()
        pendingPlay = PendingPlayRequest(
            track = nextTrack,
            playlist = remaining,
            token = requestGate.nextToken()
        )
    }
}

internal data class QueueRestorePlan(
    val tracks: List<Track>,
    val startIndex: Int,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: Int,
    val playWhenReady: Boolean = false
)

internal object QueueRestorePlanner {
    fun planRestore(
        snapshot: PersistedQueueSnapshot?,
        availableTracks: List<Track>,
        hasLivePlayerItems: Boolean,
        hasUserSelection: Boolean,
        alreadyRestored: Boolean
    ): QueueRestorePlan? {
        if (alreadyRestored || hasLivePlayerItems || hasUserSelection) return null
        if (snapshot == null || snapshot.queueIds.isEmpty() || availableTracks.isEmpty()) return null

        val byId = availableTracks.associateBy { it.id }
        val restoredTracks = snapshot.queueIds.mapNotNull { byId[it] }
        if (restoredTracks.isEmpty()) return null

        val matchedIndex = snapshot.currentTrackId?.let { targetId ->
            restoredTracks.indexOfFirst { it.id == targetId }.takeIf { it >= 0 }
        }
        val startIndex = matchedIndex ?: 0
        val startPosition = if (matchedIndex != null) snapshot.positionMs.coerceAtLeast(0L) else 0L
        val normalizedRepeat = when (snapshot.repeatMode) {
            Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL -> snapshot.repeatMode
            else -> Player.REPEAT_MODE_OFF
        }

        return QueueRestorePlan(
            tracks = restoredTracks,
            startIndex = startIndex,
            positionMs = startPosition,
            shuffleEnabled = snapshot.shuffleEnabled,
            repeatMode = normalizedRepeat,
            playWhenReady = false
        )
    }
}

internal data class QueueRemovalPlan(
    val indicesToRemove: List<Int>,
    val remainingQueueIds: List<String>,
    val nextCurrentTrackId: String?,
    val fallbackSeekIndex: Int,
    val clearQueue: Boolean,
    val removedCurrentItem: Boolean,
    val shouldResumePlayback: Boolean
)

internal object QueueRemovalPlanner {
    fun planRemoval(
        queueIds: List<String>,
        currentIndex: Int,
        removedTrackId: String,
        wasPlaying: Boolean
    ): QueueRemovalPlan {
        val indicesToRemove = queueIds.mapIndexedNotNull { index, id ->
            if (id == removedTrackId) index else null
        }
        if (indicesToRemove.isEmpty()) {
            val safeCurrent = queueIds.getOrNull(currentIndex)
            return QueueRemovalPlan(
                indicesToRemove = emptyList(),
                remainingQueueIds = queueIds,
                nextCurrentTrackId = safeCurrent,
                fallbackSeekIndex = currentIndex.coerceAtLeast(0),
                clearQueue = false,
                removedCurrentItem = false,
                shouldResumePlayback = wasPlaying
            )
        }

        val remaining = queueIds.filterNot { it == removedTrackId }
        val removedCurrent = currentIndex in queueIds.indices && queueIds[currentIndex] == removedTrackId

        if (remaining.isEmpty()) {
            return QueueRemovalPlan(
                indicesToRemove = indicesToRemove,
                remainingQueueIds = emptyList(),
                nextCurrentTrackId = null,
                fallbackSeekIndex = 0,
                clearQueue = true,
                removedCurrentItem = removedCurrent,
                shouldResumePlayback = false
            )
        }

        if (!removedCurrent) {
            val removedBeforeCurrent = if (currentIndex >= 0) {
                indicesToRemove.count { it < currentIndex }
            } else {
                0
            }
            val newIndex = (currentIndex - removedBeforeCurrent).coerceIn(0, remaining.lastIndex)
            return QueueRemovalPlan(
                indicesToRemove = indicesToRemove,
                remainingQueueIds = remaining,
                nextCurrentTrackId = remaining[newIndex],
                fallbackSeekIndex = newIndex,
                clearQueue = false,
                removedCurrentItem = false,
                shouldResumePlayback = wasPlaying
            )
        }

        val removedAtOrBefore = indicesToRemove.count { it <= currentIndex }
        val targetIndex = (currentIndex - removedAtOrBefore + 1).coerceIn(0, remaining.lastIndex)
        return QueueRemovalPlan(
            indicesToRemove = indicesToRemove,
            remainingQueueIds = remaining,
            nextCurrentTrackId = remaining[targetIndex],
            fallbackSeekIndex = targetIndex,
            clearQueue = false,
            removedCurrentItem = true,
            shouldResumePlayback = wasPlaying
        )
    }
}

internal data class QueueMovePlan(
    val fromIndex: Int,
    val toIndex: Int,
    val reorderedQueueIds: List<String>
)

internal object QueueMovePlanner {
    fun planMove(
        queueIds: List<String>,
        fromIndex: Int,
        toIndex: Int,
        expectedTrackId: String? = null
    ): QueueMovePlan? {
        if (queueIds.size < 2) return null
        if (fromIndex !in queueIds.indices || toIndex !in queueIds.indices) return null
        if (fromIndex == toIndex) return null
        val actualId = queueIds[fromIndex]
        if (actualId.isEmpty()) return null
        if (expectedTrackId != null && actualId != expectedTrackId) return null

        val reordered = queueIds.toMutableList()
        val moved = reordered.removeAt(fromIndex)
        reordered.add(toIndex, moved)
        return QueueMovePlan(
            fromIndex = fromIndex,
            toIndex = toIndex,
            reorderedQueueIds = reordered
        )
    }
}

class PlayerController(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var scope = newScope()
    private var isReleased = false

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var connectJob: Job? = null
    private var playJob: Job? = null
    private var restoreJob: Job? = null
    private var tickerJob: Job? = null

    private val sessionCoordinator = QueueSessionCoordinator()
    private var availableRestoreTracks: List<Track>? = null
    private var hasRestoredQueue: Boolean = false
    private var lastSavedTickMs: Long = 0L

    private val _state = MutableStateFlow(loadInitialPlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()
    var onMainPlaybackRequested: (() -> Unit)? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player, persist = true)
        }
    }

    private fun newScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun ensureActiveScope(): CoroutineScope {
        if (isReleased) {
            isReleased = false
            scope = newScope()
        }
        return scope
    }

    private fun loadPersistedSnapshot(): PersistedQueueSnapshot? {
        return PersistedQueueSnapshot.decode(prefs.getString(KEY_QUEUE_SNAPSHOT, null))
    }

    private fun savePersistedSnapshot(snapshot: PersistedQueueSnapshot?) {
        if (snapshot == null || snapshot.queueIds.isEmpty()) {
            prefs.edit().remove(KEY_QUEUE_SNAPSHOT).apply()
        } else {
            prefs.edit().putString(KEY_QUEUE_SNAPSHOT, PersistedQueueSnapshot.encode(snapshot)).apply()
        }
    }

    private fun loadInitialPlaybackState(): PlaybackState {
        val snapshot = loadPersistedSnapshot() ?: return PlaybackState()
        val normalizedRepeat = when (snapshot.repeatMode) {
            Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL -> snapshot.repeatMode
            else -> Player.REPEAT_MODE_OFF
        }
        return PlaybackState(
            currentTrackId = snapshot.currentTrackId,
            isPlaying = false,
            positionMs = snapshot.positionMs.coerceAtLeast(0L),
            durationMs = 0L,
            shuffleEnabled = snapshot.shuffleEnabled,
            repeatMode = normalizedRepeat,
            isConnected = false,
            queueIds = snapshot.queueIds
        )
    }

    fun connect() {
        val activeScope = ensureActiveScope()
        if (controller != null || connectJob?.isActive == true) return

        connectJob = activeScope.launch {
            var builtFuture: ListenableFuture<MediaController>? = null
            try {
                val token = SessionToken(
                    appContext,
                    ComponentName(appContext, PulsePlaybackService::class.java)
                )
                builtFuture = MediaController.Builder(appContext, token).buildAsync()
                controllerFuture = builtFuture
                val mc = builtFuture.await()
                if (isReleased || !isActive) {
                    MediaController.releaseFuture(builtFuture)
                    if (controllerFuture === builtFuture) controllerFuture = null
                    return@launch
                }
                controller = mc
                mc.addListener(listener)
                _state.update { it.copy(isConnected = true) }

                val pending = sessionCoordinator.consumePendingPlay()
                if (pending != null) {
                    hasRestoredQueue = true
                    executePlayRequest(mc, pending.track, pending.playlist, pending.token)
                } else if (mc.mediaItemCount > 0) {
                    hasRestoredQueue = true
                    syncFromPlayer(mc, persist = true)
                } else {
                    syncConnectionModesOnly(mc)
                    availableRestoreTracks?.let { tracks ->
                        maybeRestoreQueue(mc, tracks)
                    }
                }
                startPositionTicker()
            } catch (cancelled: CancellationException) {
                builtFuture?.let { future ->
                    MediaController.releaseFuture(future)
                    if (controllerFuture === future) controllerFuture = null
                }
                throw cancelled
            } catch (_: Throwable) {
                builtFuture?.let { future ->
                    runCatching { MediaController.releaseFuture(future) }
                    if (controllerFuture === future) controllerFuture = null
                }
                _state.update { it.copy(isConnected = false) }
            }
        }
    }

    fun restoreQueue(tracks: List<Track>) {
        if (isReleased) return
        availableRestoreTracks = tracks
        val mc = controller ?: return
        if (tracks.isEmpty()) return
        maybeRestoreQueue(mc, tracks)
    }

    private fun maybeRestoreQueue(mc: MediaController, availableTracks: List<Track>) {
        if (restoreJob?.isActive == true) return
        val snapshot = loadPersistedSnapshot()
        val plan = QueueRestorePlanner.planRestore(
            snapshot = snapshot,
            availableTracks = availableTracks,
            hasLivePlayerItems = mc.mediaItemCount > 0,
            hasUserSelection = sessionCoordinator.hasUserSelection || sessionCoordinator.peekPendingPlay() != null,
            alreadyRestored = hasRestoredQueue
        ) ?: return

        restoreJob = scope.launch {
            val mediaItems = withContext(Dispatchers.IO) {
                plan.tracks.map { buildMediaItem(it) }
            }
            val currentController = controller
            if (isReleased ||
                currentController !== mc ||
                mc.mediaItemCount > 0 ||
                sessionCoordinator.hasUserSelection ||
                sessionCoordinator.peekPendingPlay() != null ||
                hasRestoredQueue
            ) {
                return@launch
            }

            hasRestoredQueue = true
            mc.repeatMode = plan.repeatMode
            mc.shuffleModeEnabled = plan.shuffleEnabled
            mc.playWhenReady = false
            mc.setMediaItems(mediaItems, plan.startIndex, plan.positionMs)
            mc.prepare()
            mc.pause()

            val restoredTrack = plan.tracks.getOrNull(plan.startIndex)
            _state.update {
                it.copy(
                    currentTrackId = restoredTrack?.id,
                    isPlaying = false,
                    positionMs = plan.positionMs,
                    durationMs = restoredTrack?.durationMs?.coerceAtLeast(0L) ?: it.durationMs,
                    shuffleEnabled = plan.shuffleEnabled,
                    repeatMode = plan.repeatMode,
                    queueIds = plan.tracks.map { track -> track.id }
                )
            }
            persistCurrentPlayerSnapshot(mc, fallbackPositionMs = plan.positionMs)
        }
    }

    private fun syncConnectionModesOnly(player: Player) {
        val snapshot = loadPersistedSnapshot()
        if (snapshot == null) {
            _state.update {
                it.copy(
                    currentTrackId = null,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    shuffleEnabled = player.shuffleModeEnabled,
                    repeatMode = player.repeatMode,
                    queueIds = emptyList()
                )
            }
        }
    }

    private fun syncFromPlayer(player: Player, persist: Boolean) {
        if (player.mediaItemCount == 0 && !hasRestoredQueue && !sessionCoordinator.hasUserSelection) {
            val snapshot = loadPersistedSnapshot()
            if (snapshot != null && snapshot.queueIds.isNotEmpty()) {
                return
            }
        }

        val currentId = player.currentMediaItem?.mediaId
        val duration = player.duration.takeIf { it > 0 } ?: 0L
        val position = player.currentPosition.coerceAtLeast(0L)
        val count = player.mediaItemCount
        val queueIds = if (count > 0) {
            List(count) { i -> player.getMediaItemAt(i).mediaId }
        } else {
            emptyList()
        }
        _state.update {
            it.copy(
                currentTrackId = currentId,
                isPlaying = player.isPlaying,
                positionMs = position,
                durationMs = duration,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode,
                queueIds = queueIds
            )
        }
        if (persist && player.mediaItemCount > 0) {
            persistCurrentPlayerSnapshot(player)
        }
    }

    private fun persistCurrentPlayerSnapshot(player: Player, fallbackPositionMs: Long? = null) {
        val count = player.mediaItemCount
        if (count <= 0) return
        val ids = ArrayList<String>(count)
        for (i in 0 until count) {
            val id = player.getMediaItemAt(i).mediaId
            if (id.isNotEmpty()) {
                ids.add(id)
            }
        }
        if (ids.isEmpty()) return

        val currentId = player.currentMediaItem?.mediaId ?: ids.firstOrNull()
        val position = (fallbackPositionMs ?: player.currentPosition).coerceAtLeast(0L)
        val snapshot = PersistedQueueSnapshot(
            queueIds = ids,
            currentTrackId = currentId,
            positionMs = position,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode
        )
        savePersistedSnapshot(snapshot)
        lastSavedTickMs = System.currentTimeMillis()
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val p = controller
                if (p != null && p.isPlaying) {
                    val position = p.currentPosition.coerceAtLeast(0L)
                    val duration = p.duration.takeIf { it > 0 } ?: _state.value.durationMs
                    _state.update {
                        it.copy(
                            positionMs = position,
                            durationMs = duration
                        )
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastSavedTickMs >= POSITION_SAVE_INTERVAL_MS) {
                        persistCurrentPlayerSnapshot(p, fallbackPositionMs = position)
                    }
                }
                delay(250L)
            }
        }
    }

    fun playTrack(track: Track, playlist: List<Track>) {
        onMainPlaybackRequested?.invoke()
        val activeScope = ensureActiveScope()
        restoreJob?.cancel()
        playJob?.cancel()

        val effectivePlaylist = if (playlist.none { it.id == track.id }) {
            listOf(track) + playlist
        } else {
            playlist
        }

        _state.update {
            it.copy(
                currentTrackId = track.id,
                positionMs = 0L,
                durationMs = track.durationMs.coerceAtLeast(0L)
            )
        }

        val p = controller
        if (p == null) {
            val pending = sessionCoordinator.enqueuePendingPlay(track, effectivePlaylist)
            savePersistedSnapshot(
                PersistedQueueSnapshot(
                    queueIds = pending.playlist.map { it.id },
                    currentTrackId = track.id,
                    positionMs = 0L,
                    shuffleEnabled = _state.value.shuffleEnabled,
                    repeatMode = _state.value.repeatMode
                )
            )
            connect()
            return
        }

        val token = sessionCoordinator.beginPlayRequest()
        sessionCoordinator.consumePendingPlay()
        hasRestoredQueue = true

        playJob = activeScope.launch {
            executePlayRequest(p, track, effectivePlaylist, token)
        }
    }

    private suspend fun executePlayRequest(
        targetController: MediaController,
        track: Track,
        playlist: List<Track>,
        token: Long
    ) {
        val startIndex = playlist.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val mediaItems = withContext(Dispatchers.IO) {
            playlist.map { buildMediaItem(it) }
        }
        if (isReleased || controller !== targetController || !sessionCoordinator.requestGate.isLatest(token)) {
            return
        }
        sessionCoordinator.clearPendingPlayIfToken(token)
        targetController.setMediaItems(mediaItems, startIndex, 0L)
        targetController.prepare()
        targetController.play()
        syncFromPlayer(targetController, persist = true)
    }

    fun removeTrack(trackId: String) {
        if (trackId.isBlank()) return

        sessionCoordinator.removeTrackFromPending(trackId)
        availableRestoreTracks = availableRestoreTracks?.filterNot { it.id == trackId }

        val updatedSnapshot = loadPersistedSnapshot()?.withoutTrack(trackId)
        savePersistedSnapshot(updatedSnapshot)

        val p = controller
        if (p == null) {
            if (_state.value.currentTrackId == trackId) {
                _state.update {
                    it.copy(
                        currentTrackId = updatedSnapshot?.currentTrackId,
                        isPlaying = false,
                        positionMs = updatedSnapshot?.positionMs ?: 0L,
                        durationMs = 0L
                    )
                }
            }
            return
        }

        val count = p.mediaItemCount
        if (count == 0) {
            if (_state.value.currentTrackId == trackId) {
                _state.update {
                    it.copy(
                        currentTrackId = updatedSnapshot?.currentTrackId,
                        isPlaying = false,
                        positionMs = updatedSnapshot?.positionMs ?: 0L,
                        durationMs = 0L
                    )
                }
            }
            return
        }

        val queueIds = (0 until count).map { p.getMediaItemAt(it).mediaId }
        val plan = QueueRemovalPlanner.planRemoval(
            queueIds = queueIds,
            currentIndex = p.currentMediaItemIndex,
            removedTrackId = trackId,
            wasPlaying = p.isPlaying || p.playWhenReady
        )
        if (plan.indicesToRemove.isEmpty()) return

        if (plan.clearQueue) {
            playJob?.cancel()
            sessionCoordinator.requestGate.nextToken()
            p.stop()
            p.clearMediaItems()
            savePersistedSnapshot(null)
            _state.update {
                it.copy(
                    currentTrackId = null,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    queueIds = emptyList()
                )
            }
            return
        }

        for (index in plan.indicesToRemove.asReversed()) {
            if (index in 0 until p.mediaItemCount) {
                p.removeMediaItem(index)
            }
        }

        if (plan.removedCurrentItem && p.mediaItemCount > 0) {
            val currentMediaId = p.currentMediaItem?.mediaId
            if (currentMediaId == null || currentMediaId != plan.nextCurrentTrackId) {
                val desiredIdx = (0 until p.mediaItemCount)
                    .firstOrNull { p.getMediaItemAt(it).mediaId == plan.nextCurrentTrackId }
                    ?: plan.fallbackSeekIndex.coerceIn(0, p.mediaItemCount - 1)
                p.seekTo(desiredIdx, 0L)
            } else {
                p.seekTo(0L)
            }
            if (plan.shouldResumePlayback) {
                p.prepare()
                p.play()
            } else {
                p.pause()
            }
        }

        syncFromPlayer(p, persist = true)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int, expectedTrackId: String): Boolean {
        if (isReleased || expectedTrackId.isEmpty()) return false
        val p = controller ?: return false
        if (!p.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) return false
        val count = p.mediaItemCount
        if (count < 2) return false
        val liveIds = List(count) { i -> p.getMediaItemAt(i).mediaId }
        val plan = QueueMovePlanner.planMove(
            queueIds = liveIds,
            fromIndex = fromIndex,
            toIndex = toIndex,
            expectedTrackId = expectedTrackId
        ) ?: return false

        p.moveMediaItem(plan.fromIndex, plan.toIndex)
        syncFromPlayer(p, persist = true)
        return true
    }

    private fun buildMediaItem(track: Track): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(
                if (track.source == TrackSource.LOCAL) {
                    CopyText.Local.text(appContext.playerLanguage)
                } else {
                    track.source.label
                }
            )

        // Use artwork URI instead of reading all artwork bytes into every queued MediaItem;
        // PulsePlaybackService decodes local artwork URIs on demand for lockscreen / Dynamic Island.
        track.artworkPath?.let { path ->
            val file = File(path)
            if (file.exists() && file.length() > 0L) {
                metadataBuilder.setArtworkUri(Uri.fromFile(file))
            }
        }

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.fromFile(File(track.audioPath)))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    fun isPlayingNow(): Boolean = controller?.isPlaying == true || _state.value.isPlaying

    fun pauseForPreview(): Boolean {
        val p = controller ?: return false
        if (!p.isPlaying) return false
        p.pause()
        persistCurrentPlayerSnapshot(p)
        return true
    }

    fun resumeAfterPreview() {
        val p = controller ?: return
        if (p.mediaItemCount == 0 || p.isPlaying) return
        if (p.playbackState == Player.STATE_IDLE) {
            p.prepare()
        }
        p.play()
    }

    fun togglePlayPause() {
        val p = controller ?: return
        if (p.isPlaying) {
            p.pause()
            persistCurrentPlayerSnapshot(p)
        } else {
            onMainPlaybackRequested?.invoke()
            if (p.playbackState == Player.STATE_IDLE && p.mediaItemCount > 0) {
                p.prepare()
            }
            p.play()
        }
    }

    // Read on the main thread while timed lyrics are visible, independent of the UI ticker.
    fun lyricPosition(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs

    fun seekTo(positionMs: Long) {
        val p = controller ?: return
        val coerced = positionMs.coerceAtLeast(0L)
        p.seekTo(coerced)
        _state.update { it.copy(positionMs = coerced) }
        persistCurrentPlayerSnapshot(p, fallbackPositionMs = coerced)
    }

    fun skipNext() {
        val p = controller ?: return
        onMainPlaybackRequested?.invoke()
        if (p.hasNextMediaItem()) {
            p.seekToNextMediaItem()
        } else if (p.mediaItemCount > 0) {
            p.seekTo(0, 0L)
        }
    }

    fun skipPrevious() {
        val p = controller ?: return
        onMainPlaybackRequested?.invoke()
        if (p.currentPosition > 3000L) {
            p.seekTo(0L)
        } else if (p.hasPreviousMediaItem()) {
            p.seekToPreviousMediaItem()
        } else {
            p.seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val p = controller
        if (p == null) {
            val next = !_state.value.shuffleEnabled
            _state.update { it.copy(shuffleEnabled = next) }
            loadPersistedSnapshot()?.let { savePersistedSnapshot(it.copy(shuffleEnabled = next)) }
            return
        }
        val next = !p.shuffleModeEnabled
        p.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
        persistCurrentPlayerSnapshot(p)
    }

    fun cycleRepeatMode() {
        val p = controller
        if (p == null) {
            val next = when (_state.value.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            _state.update { it.copy(repeatMode = next) }
            loadPersistedSnapshot()?.let { savePersistedSnapshot(it.copy(repeatMode = next)) }
            return
        }
        val next = when (p.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        p.repeatMode = next
        _state.update { it.copy(repeatMode = next) }
        persistCurrentPlayerSnapshot(p)
    }

    fun release() {
        controller?.let { persistCurrentPlayerSnapshot(it) }
        isReleased = true
        tickerJob?.cancel()
        tickerJob = null
        playJob?.cancel()
        playJob = null
        restoreJob?.cancel()
        restoreJob = null
        connectJob?.cancel()
        connectJob = null

        val activeController = controller
        controller = null
        activeController?.removeListener(listener)

        val future = controllerFuture
        controllerFuture = null
        if (future != null) {
            MediaController.releaseFuture(future)
        } else {
            activeController?.release()
        }

        _state.update { it.copy(isConnected = false) }
        scope.cancel()
    }

    private companion object {
        const val PREFS_NAME = "pulse_playback_queue_prefs"
        const val KEY_QUEUE_SNAPSHOT = "queue_snapshot_v1"
        const val POSITION_SAVE_INTERVAL_MS = 2_000L
    }
}
