package com.pulse.player.stats

import java.time.Instant
import java.time.ZoneId

/**
 * Tracks real elapsed listening time for a single primary player.
 * Uses a monotonic elapsed clock for durations (immune to seek jumps and speed changes)
 * and a wall clock + time zone only to split elapsed segments at local midnight.
 */
class ListeningStatsTracker(
    private val elapsedClock: () -> Long,
    private val wallClock: () -> Long,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() }
) {
    private var currentTrack: TrackSnapshot? = null
    private var isPlaying: Boolean = false
    private var activeSinceElapsedMs: Long? = null

    val isActive: Boolean
        get() = activeSinceElapsedMs != null

    fun syncState(
        isPlaying: Boolean,
        track: TrackSnapshot?,
        nowElapsedMs: Long = elapsedClock(),
        nowWallMs: Long = wallClock()
    ): List<DailyTrackStat> {
        val flushed = flushActive(nowElapsedMs, nowWallMs)
        this.isPlaying = isPlaying
        this.currentTrack = track
        this.activeSinceElapsedMs = if (isPlaying && track != null) nowElapsedMs else null
        return flushed
    }

    fun onMediaItemTransition(
        nextTrack: TrackSnapshot?,
        isPlaying: Boolean,
        nowElapsedMs: Long = elapsedClock(),
        nowWallMs: Long = wallClock()
    ): List<DailyTrackStat> {
        // Attribute elapsed time prior to the transition to the previous snapshot.
        val flushed = flushActive(nowElapsedMs, nowWallMs)
        this.isPlaying = isPlaying
        this.currentTrack = nextTrack
        this.activeSinceElapsedMs = if (isPlaying && nextTrack != null) nowElapsedMs else null
        return flushed
    }

    fun onMetadataChanged(
        updatedTrack: TrackSnapshot?,
        isPlaying: Boolean,
        nowElapsedMs: Long = elapsedClock(),
        nowWallMs: Long = wallClock()
    ): List<DailyTrackStat> {
        val flushed = flushActive(nowElapsedMs, nowWallMs)
        this.isPlaying = isPlaying
        this.currentTrack = updatedTrack
        this.activeSinceElapsedMs = if (isPlaying && updatedTrack != null) nowElapsedMs else null
        return flushed
    }

    fun onPositionDiscontinuity(
        isPlaying: Boolean,
        track: TrackSnapshot?,
        nowElapsedMs: Long = elapsedClock(),
        nowWallMs: Long = wallClock()
    ): List<DailyTrackStat> {
        val flushed = flushActive(nowElapsedMs, nowWallMs)
        this.isPlaying = isPlaying
        this.currentTrack = track
        this.activeSinceElapsedMs = if (isPlaying && track != null) nowElapsedMs else null
        return flushed
    }

    fun onPlaybackParametersChanged(
        isPlaying: Boolean,
        track: TrackSnapshot?,
        nowElapsedMs: Long = elapsedClock(),
        nowWallMs: Long = wallClock()
    ): List<DailyTrackStat> {
        val flushed = flushActive(nowElapsedMs, nowWallMs)
        this.isPlaying = isPlaying
        this.currentTrack = track
        this.activeSinceElapsedMs = if (isPlaying && track != null) nowElapsedMs else null
        return flushed
    }

    fun checkpoint(
        nowElapsedMs: Long = elapsedClock(),
        nowWallMs: Long = wallClock()
    ): List<DailyTrackStat> {
        val flushed = flushActive(nowElapsedMs, nowWallMs)
        if (isPlaying && currentTrack != null) {
            activeSinceElapsedMs = nowElapsedMs
        }
        return flushed
    }

    fun detach(
        nowElapsedMs: Long = elapsedClock(),
        nowWallMs: Long = wallClock()
    ): List<DailyTrackStat> {
        val flushed = flushActive(nowElapsedMs, nowWallMs)
        isPlaying = false
        currentTrack = null
        activeSinceElapsedMs = null
        return flushed
    }

    /**
     * Discards any un-flushed elapsed duration and restarts the active baseline at [nowElapsedMs]
     * if playback is currently active. Used when clearing statistics while playing.
     */
    fun resetBaseline(nowElapsedMs: Long = elapsedClock()) {
        activeSinceElapsedMs = if (isPlaying && currentTrack != null) nowElapsedMs else null
    }

    private fun flushActive(nowElapsedMs: Long, nowWallMs: Long): List<DailyTrackStat> {
        val startElapsed = activeSinceElapsedMs ?: return emptyList()
        val track = currentTrack ?: run {
            activeSinceElapsedMs = null
            return emptyList()
        }
        val durationMs = nowElapsedMs - startElapsed
        activeSinceElapsedMs = null
        if (durationMs <= 0L) return emptyList()
        return splitByLocalMidnight(
            track = track,
            durationMs = durationMs,
            endWallMs = nowWallMs,
            zoneId = zoneIdProvider()
        )
    }

    companion object {
        const val CHECKPOINT_INTERVAL_MS: Long = 15_000L

        fun splitByLocalMidnight(
            track: TrackSnapshot,
            durationMs: Long,
            endWallMs: Long,
            zoneId: ZoneId
        ): List<DailyTrackStat> {
            if (durationMs <= 0L) return emptyList()
            val result = ArrayList<DailyTrackStat>(2)
            var cursor = endWallMs - durationMs
            while (cursor < endWallMs) {
                val localDate = Instant.ofEpochMilli(cursor).atZone(zoneId).toLocalDate()
                val nextMidnightMs = localDate.plusDays(1)
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
                val segmentEnd = minOf(endWallMs, nextMidnightMs)
                if (segmentEnd <= cursor) break
                result.add(
                    DailyTrackStat(
                        dayKey = localDate.toString(),
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        listenedMs = segmentEnd - cursor
                    )
                )
                cursor = segmentEnd
            }
            return result
        }
    }
}
