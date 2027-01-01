package com.pulse.player.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ListeningStatsTest {

    private class FakeClock(
        var elapsedMs: Long = 1_000L,
        var wallMs: Long = 1_700_000_000_000L
    ) {
        fun advance(ms: Long) {
            elapsedMs += ms
            wallMs += ms
        }
    }

    private val utc: ZoneId = ZoneId.of("UTC")

    private fun wallMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Long {
        return ZonedDateTime.of(year, month, day, hour, minute, second, 0, utc)
            .toInstant()
            .toEpochMilli()
    }

    @Test
    fun transitionAttributesElapsedTimeToPreviousTrack() {
        val clock = FakeClock(elapsedMs = 1_000L, wallMs = wallMillis(2026, 6, 1, 12, 0, 0))
        val tracker = ListeningStatsTracker({ clock.elapsedMs }, { clock.wallMs }, { utc })
        val trackA = TrackSnapshot("a", "Track A", "Artist A")
        val trackB = TrackSnapshot("b", "Track B", "Artist B")

        assertTrue(tracker.syncState(isPlaying = true, track = trackA).isEmpty())
        clock.advance(12_000L)

        val flushedOnTransition = tracker.onMediaItemTransition(nextTrack = trackB, isPlaying = true)
        assertEquals(1, flushedOnTransition.size)
        assertEquals("a", flushedOnTransition[0].trackId)
        assertEquals("Track A", flushedOnTransition[0].title)
        assertEquals(12_000L, flushedOnTransition[0].listenedMs)

        clock.advance(5_000L)
        val flushedOnDetach = tracker.detach()
        assertEquals(1, flushedOnDetach.size)
        assertEquals("b", flushedOnDetach[0].trackId)
        assertEquals(5_000L, flushedOnDetach[0].listenedMs)
    }

    @Test
    fun pauseAndBufferingDoNotCountElapsedTime() {
        val clock = FakeClock(elapsedMs = 0L, wallMs = wallMillis(2026, 6, 1, 14, 0, 0))
        val tracker = ListeningStatsTracker({ clock.elapsedMs }, { clock.wallMs }, { utc })
        val track = TrackSnapshot("t1", "Song", "Singer")

        tracker.syncState(isPlaying = true, track = track)
        clock.advance(4_000L)
        val onPause = tracker.syncState(isPlaying = false, track = track)
        assertEquals(4_000L, onPause.sumOf { it.listenedMs })

        // Time spent paused / buffering must not be counted.
        clock.advance(60_000L)
        val onResume = tracker.syncState(isPlaying = true, track = track)
        assertTrue(onResume.isEmpty())

        clock.advance(3_000L)
        val final = tracker.detach()
        assertEquals(3_000L, final.sumOf { it.listenedMs })
    }

    @Test
    fun seekAndSpeedChangesCountOnlyRealElapsedTime() {
        val clock = FakeClock(elapsedMs = 10_000L, wallMs = wallMillis(2026, 6, 1, 16, 0, 0))
        val tracker = ListeningStatsTracker({ clock.elapsedMs }, { clock.wallMs }, { utc })
        val track = TrackSnapshot("t1", "Speedy", "Artist")

        tracker.syncState(isPlaying = true, track = track)
        // Simulate seeking forward by 2 minutes in media position while only 2s real time passed.
        clock.advance(2_000L)
        val onSeek = tracker.onPositionDiscontinuity(isPlaying = true, track = track)
        assertEquals(2_000L, onSeek.sumOf { it.listenedMs })

        // Simulate changing playback speed to 2.0x while only 7s real time passed.
        clock.advance(7_000L)
        val onSpeed = tracker.onPlaybackParametersChanged(isPlaying = true, track = track)
        assertEquals(7_000L, onSpeed.sumOf { it.listenedMs })

        clock.advance(3_000L)
        val onDetach = tracker.detach()
        assertEquals(3_000L, onDetach.sumOf { it.listenedMs })
    }

    @Test
    fun splitsElapsedIntervalAcrossLocalMidnight() {
        val zone = ZoneId.of("Europe/Kyiv")
        val endWall = ZonedDateTime.of(2026, 6, 2, 0, 0, 10, 0, zone).toInstant().toEpochMilli()
        val track = TrackSnapshot("night", "Midnight", "Owl")

        val split = ListeningStatsTracker.splitByLocalMidnight(
            track = track,
            durationMs = 25_000L,
            endWallMs = endWall,
            zoneId = zone
        )

        assertEquals(2, split.size)
        assertEquals("2026-06-01", split[0].dayKey)
        assertEquals(15_000L, split[0].listenedMs)
        assertEquals("2026-06-02", split[1].dayKey)
        assertEquals(10_000L, split[1].listenedMs)
    }

    @Test
    fun resetBaselineWhilePlayingDiscardsPendingAndContinuesCleanly() {
        val clock = FakeClock(elapsedMs = 5_000L, wallMs = wallMillis(2026, 6, 1, 18, 0, 0))
        val tracker = ListeningStatsTracker({ clock.elapsedMs }, { clock.wallMs }, { utc })
        val track = TrackSnapshot("t1", "Loop", "Artist")

        tracker.syncState(isPlaying = true, track = track)
        clock.advance(10_000L)

        // Reset baseline synchronously while playing (as clearStatsAsync does).
        tracker.resetBaseline(clock.elapsedMs)
        assertTrue(tracker.isActive)

        clock.advance(4_000L)
        val afterReset = tracker.detach()
        assertEquals(1, afterReset.size)
        assertEquals(4_000L, afterReset[0].listenedMs)
    }

    @Test
    fun aggregationSupportsRollingRangesFavoritesAndCurrentMetadata() {
        val today = LocalDate.of(2026, 6, 10)
        val records = listOf(
            // Today (inside 7, 30, 365)
            DailyTrackStat("2026-06-10", "fav1", "Old Title", "Old Artist", 10_000L),
            DailyTrackStat("2026-06-10", "other", "Other Track", "Artist B", 5_000L),
            // 6 days ago (edge of 7-day rolling window incl today)
            DailyTrackStat("2026-06-04", "fav2", "Fav Two", "Artist A", 8_000L),
            // 7 days ago (outside 7-day window, inside 30 and 365)
            DailyTrackStat("2026-06-03", "fav1", "Old Title", "Old Artist", 20_000L),
            // 29 days ago (edge of 30-day window)
            DailyTrackStat("2026-05-12", "other", "Other Track", "Artist B", 12_000L),
            // 30 days ago (outside 30, inside 365)
            DailyTrackStat("2026-05-11", "old", "Old Song", "Artist C", 40_000L),
            // 365 days ago (outside 365-day window incl today)
            DailyTrackStat("2025-06-10", "ancient", "Ancient", "Artist Z", 99_000L)
        )
        val libraryMeta = mapOf(
            "fav1" to TrackLibraryMeta("fav1", "Current Title", "Artist A")
        )
        val favorites = setOf("fav1", "fav2")

        val summary7 = ListeningStatsAggregator.aggregate(records, StatsRange.LAST_7_DAYS, today, libraryMeta, favorites)
        assertEquals("2026-06-04", summary7.startDayKey)
        assertEquals("2026-06-10", summary7.endDayKey)
        assertEquals(7, summary7.dailyTotals.size)
        assertEquals(23_000L, summary7.totalListenedMs)
        assertEquals(18_000L, summary7.favoriteTotalListenedMs)
        assertEquals("fav1", summary7.topTracks[0].trackId)
        assertEquals("Current Title", summary7.topTracks[0].title)
        assertEquals("Artist A", summary7.topTracks[0].artist)
        assertEquals(listOf("fav1", "fav2"), summary7.favoriteTopTracks.map { it.trackId })
        assertEquals("Artist A", summary7.topArtists[0].artist)
        assertEquals(18_000L, summary7.topArtists[0].listenedMs)

        val summary30 = ListeningStatsAggregator.aggregate(records, StatsRange.LAST_30_DAYS, today, libraryMeta, favorites)
        assertEquals("2026-05-12", summary30.startDayKey)
        assertEquals(30, summary30.dailyTotals.size)
        assertEquals(55_000L, summary30.totalListenedMs)
        assertEquals(38_000L, summary30.favoriteTotalListenedMs)

        val summary365 = ListeningStatsAggregator.aggregate(records, StatsRange.LAST_365_DAYS, today, libraryMeta, favorites)
        assertEquals("2025-06-11", summary365.startDayKey)
        assertEquals(365, summary365.dailyTotals.size)
        assertEquals(95_000L, summary365.totalListenedMs)
    }
}
