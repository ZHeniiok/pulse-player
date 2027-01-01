package com.pulse.player.player

import androidx.media3.common.Player
import com.pulse.player.data.Track
import com.pulse.player.data.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerQueueStateTest {

    private fun track(
        id: String,
        title: String = "Title $id",
        audioPath: String = "/tmp/$id.m4a",
        artworkPath: String? = "/tmp/$id.jpg"
    ) = Track(
        id = id,
        title = title,
        artist = "Artist $id",
        source = TrackSource.LOCAL,
        audioPath = audioPath,
        artworkPath = artworkPath,
        durationMs = 180_000L
    )

    @Test
    fun rapidTapsDiscardStalePlayRequests() {
        val gate = PlayRequestGate()
        val first = gate.nextToken()
        val second = gate.nextToken()
        val third = gate.nextToken()

        assertFalse(gate.isLatest(first))
        assertFalse(gate.isLatest(second))
        assertTrue(gate.isLatest(third))
    }

    @Test
    fun playBeforeConnectedBuffersLatestRequestAndClearsAfterConsume() {
        val coordinator = QueueSessionCoordinator()
        val t1 = track("t1")
        val t2 = track("t2")
        val list1 = listOf(t1, t2)
        val list2 = listOf(t2, t1)

        coordinator.enqueuePendingPlay(t1, list1)
        coordinator.enqueuePendingPlay(t2, list2)

        assertTrue(coordinator.hasUserSelection)
        val pending = coordinator.consumePendingPlay()
        assertNotNull(pending)
        assertEquals("t2", pending!!.track.id)
        assertEquals(listOf("t2", "t1"), pending.playlist.map { it.id })
        assertNull(coordinator.consumePendingPlay())
    }

    @Test
    fun restoreQueueBuildsPausedPlaybackPlanFromPersistedSnapshotAndAvailableTracks() {
        val snapshot = PersistedQueueSnapshot(
            queueIds = listOf("a", "missing", "b", "c"),
            currentTrackId = "b",
            positionMs = 42_500L,
            shuffleEnabled = true,
            repeatMode = Player.REPEAT_MODE_ALL
        )
        val available = listOf(track("c"), track("a"), track("b"), track("d"))

        val plan = QueueRestorePlanner.planRestore(
            snapshot = snapshot,
            availableTracks = available,
            hasLivePlayerItems = false,
            hasUserSelection = false,
            alreadyRestored = false
        )

        assertNotNull(plan)
        assertEquals(listOf("a", "b", "c"), plan!!.tracks.map { it.id })
        assertEquals(1, plan.startIndex)
        assertEquals(42_500L, plan.positionMs)
        assertTrue(plan.shuffleEnabled)
        assertEquals(Player.REPEAT_MODE_ALL, plan.repeatMode)
        assertFalse(plan.playWhenReady)
    }

    @Test
    fun restoreQueueFallsBackToFirstSurvivingTrackAtZeroWhenCurrentDeleted() {
        val snapshot = PersistedQueueSnapshot(
            queueIds = listOf("deleted", "b", "c"),
            currentTrackId = "deleted",
            positionMs = 99_000L,
            shuffleEnabled = false,
            repeatMode = Player.REPEAT_MODE_ONE
        )
        val available = listOf(track("b"), track("c"))

        val plan = QueueRestorePlanner.planRestore(
            snapshot = snapshot,
            availableTracks = available,
            hasLivePlayerItems = false,
            hasUserSelection = false,
            alreadyRestored = false
        )

        assertNotNull(plan)
        assertEquals(listOf("b", "c"), plan!!.tracks.map { it.id })
        assertEquals(0, plan.startIndex)
        assertEquals(0L, plan.positionMs)
        assertFalse(plan.playWhenReady)
    }

    @Test
    fun restoreQueueNeverOverridesLiveSessionOrUserSelection() {
        val snapshot = PersistedQueueSnapshot(
            queueIds = listOf("a", "b"),
            currentTrackId = "a",
            positionMs = 12_000L,
            shuffleEnabled = false,
            repeatMode = Player.REPEAT_MODE_OFF
        )
        val available = listOf(track("a"), track("b"))

        assertNull(
            QueueRestorePlanner.planRestore(
                snapshot = snapshot,
                availableTracks = available,
                hasLivePlayerItems = true,
                hasUserSelection = false,
                alreadyRestored = false
            )
        )
        assertNull(
            QueueRestorePlanner.planRestore(
                snapshot = snapshot,
                availableTracks = available,
                hasLivePlayerItems = false,
                hasUserSelection = true,
                alreadyRestored = false
            )
        )
        assertNull(
            QueueRestorePlanner.planRestore(
                snapshot = snapshot,
                availableTracks = available,
                hasLivePlayerItems = false,
                hasUserSelection = false,
                alreadyRestored = true
            )
        )
    }

    @Test
    fun snapshotSerializationRoundTripsQueueStateDeterministically() {
        val original = PersistedQueueSnapshot(
            queueIds = listOf("id-1", "id-2", "id-3"),
            currentTrackId = "id-2",
            positionMs = 15_320L,
            shuffleEnabled = true,
            repeatMode = Player.REPEAT_MODE_ONE
        )

        val encoded = PersistedQueueSnapshot.encode(original)
        val decoded = PersistedQueueSnapshot.decode(encoded)

        assertEquals(original, decoded)
        assertNull(PersistedQueueSnapshot.decode(null))
        assertNull(PersistedQueueSnapshot.decode(""))
        assertNull(PersistedQueueSnapshot.decode("not-json"))
    }

    @Test
    fun removeTrackComputesNonCurrentCurrentMiddleLastAndSingleRemovalActions() {
        // Removing non-current item removes matching index without touching current playback
        val nonCurrent = QueueRemovalPlanner.planRemoval(
            queueIds = listOf("a", "b", "c"),
            currentIndex = 1,
            removedTrackId = "a",
            wasPlaying = true
        )
        assertEquals(listOf(0), nonCurrent.indicesToRemove)
        assertEquals(listOf("b", "c"), nonCurrent.remainingQueueIds)
        assertEquals("b", nonCurrent.nextCurrentTrackId)
        assertFalse(nonCurrent.clearQueue)
        assertFalse(nonCurrent.removedCurrentItem)

        // Removing current middle item advances to successor and preserves play state
        val currentMiddle = QueueRemovalPlanner.planRemoval(
            queueIds = listOf("a", "b", "c"),
            currentIndex = 1,
            removedTrackId = "b",
            wasPlaying = true
        )
        assertEquals(listOf(1), currentMiddle.indicesToRemove)
        assertEquals(listOf("a", "c"), currentMiddle.remainingQueueIds)
        assertEquals("c", currentMiddle.nextCurrentTrackId)
        assertEquals(1, currentMiddle.fallbackSeekIndex)
        assertTrue(currentMiddle.removedCurrentItem)
        assertTrue(currentMiddle.shouldResumePlayback)

        // Removing current last item moves to new last item
        val currentLast = QueueRemovalPlanner.planRemoval(
            queueIds = listOf("a", "b"),
            currentIndex = 1,
            removedTrackId = "b",
            wasPlaying = false
        )
        assertEquals(listOf(1), currentLast.indicesToRemove)
        assertEquals(listOf("a"), currentLast.remainingQueueIds)
        assertEquals("a", currentLast.nextCurrentTrackId)
        assertEquals(0, currentLast.fallbackSeekIndex)
        assertTrue(currentLast.removedCurrentItem)
        assertFalse(currentLast.shouldResumePlayback)

        // Removing the sole item clears queue
        val sole = QueueRemovalPlanner.planRemoval(
            queueIds = listOf("only"),
            currentIndex = 0,
            removedTrackId = "only",
            wasPlaying = true
        )
        assertEquals(listOf(0), sole.indicesToRemove)
        assertTrue(sole.remainingQueueIds.isEmpty())
        assertNull(sole.nextCurrentTrackId)
        assertTrue(sole.clearQueue)
    }

    @Test
    fun removeTrackAlsoUpdatesPendingPlayAndPersistedSnapshotForSoftDelete() {
        val coordinator = QueueSessionCoordinator()
        val t1 = track("t1")
        val t2 = track("t2")
        val t3 = track("t3")
        coordinator.enqueuePendingPlay(t2, listOf(t1, t2, t3))

        coordinator.removeTrackFromPending("t2")
        val updatedPending = coordinator.consumePendingPlay()
        assertNotNull(updatedPending)
        assertEquals("t3", updatedPending!!.track.id)
        assertEquals(listOf("t1", "t3"), updatedPending.playlist.map { it.id })

        val persisted = PersistedQueueSnapshot(
            queueIds = listOf("t1", "t2", "t3"),
            currentTrackId = "t2",
            positionMs = 50_000L,
            shuffleEnabled = true,
            repeatMode = Player.REPEAT_MODE_ALL
        ).withoutTrack("t2")

        assertNotNull(persisted)
        assertEquals(listOf("t1", "t3"), persisted!!.queueIds)
        assertEquals("t3", persisted.currentTrackId)
        assertEquals(0L, persisted.positionMs)
        assertTrue(persisted.shuffleEnabled)
        assertEquals(Player.REPEAT_MODE_ALL, persisted.repeatMode)

        assertNull(persisted.withoutTrack("t1")?.withoutTrack("t3"))
    }
}
