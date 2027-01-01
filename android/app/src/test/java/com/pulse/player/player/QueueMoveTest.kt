package com.pulse.player.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class QueueMoveTest {

    @Test
    fun moveUpAdjacent() {
        val plan = QueueMovePlanner.planMove(
            queueIds = listOf("a", "b", "c"),
            fromIndex = 1,
            toIndex = 0,
            expectedTrackId = "b"
        )
        assertNotNull(plan)
        assertEquals(1, plan!!.fromIndex)
        assertEquals(0, plan.toIndex)
        assertEquals(listOf("b", "a", "c"), plan.reorderedQueueIds)
    }

    @Test
    fun moveDownAdjacent() {
        val plan = QueueMovePlanner.planMove(
            queueIds = listOf("a", "b", "c"),
            fromIndex = 1,
            toIndex = 2,
            expectedTrackId = "b"
        )
        assertNotNull(plan)
        assertEquals(1, plan!!.fromIndex)
        assertEquals(2, plan.toIndex)
        assertEquals(listOf("a", "c", "b"), plan.reorderedQueueIds)
    }

    @Test
    fun moveNonAdjacentBothDirections() {
        val up = QueueMovePlanner.planMove(
            queueIds = listOf("a", "b", "c", "d"),
            fromIndex = 3,
            toIndex = 0,
            expectedTrackId = "d"
        )
        assertEquals(listOf("d", "a", "b", "c"), up?.reorderedQueueIds)

        val down = QueueMovePlanner.planMove(
            queueIds = listOf("a", "b", "c", "d"),
            fromIndex = 0,
            toIndex = 3,
            expectedTrackId = "a"
        )
        assertEquals(listOf("b", "c", "d", "a"), down?.reorderedQueueIds)
    }

    @Test
    fun rejectsStaleExpectedTrackId() {
        val plan = QueueMovePlanner.planMove(
            queueIds = listOf("a", "b", "c"),
            fromIndex = 1,
            toIndex = 0,
            expectedTrackId = "c"
        )
        assertNull(plan)
    }

    @Test
    fun rejectsSameIndexAndOutOfBoundsAndTooShort() {
        assertNull(QueueMovePlanner.planMove(listOf("a", "b"), 0, 0, "a"))
        assertNull(QueueMovePlanner.planMove(listOf("a", "b"), -1, 0, "a"))
        assertNull(QueueMovePlanner.planMove(listOf("a", "b"), 0, 2, "a"))
        assertNull(QueueMovePlanner.planMove(listOf("a"), 0, 0, "a"))
        assertNull(QueueMovePlanner.planMove(emptyList(), 0, 1, "a"))
    }

    @Test
    fun rejectsEmptyMediaIdAtSource() {
        assertNull(QueueMovePlanner.planMove(listOf("", "b"), 0, 1, ""))
    }

    @Test
    fun preservesUnavailableIdsAtExactIndices() {
        val plan = QueueMovePlanner.planMove(
            queueIds = listOf("missing-1", "a", "missing-2"),
            fromIndex = 2,
            toIndex = 1,
            expectedTrackId = "missing-2"
        )
        assertEquals(listOf("missing-1", "missing-2", "a"), plan?.reorderedQueueIds)
    }

    @Test
    fun handlesDuplicateIdsByIndex() {
        val plan = QueueMovePlanner.planMove(
            queueIds = listOf("a", "b", "a"),
            fromIndex = 2,
            toIndex = 1,
            expectedTrackId = "a"
        )
        assertEquals(listOf("a", "a", "b"), plan?.reorderedQueueIds)
    }
}
