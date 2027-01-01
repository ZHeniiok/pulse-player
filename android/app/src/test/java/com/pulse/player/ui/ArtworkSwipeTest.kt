package com.pulse.player.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkSwipeTest {

    @Test
    fun leftSwipePastThresholdTriggersNext() {
        val result = ArtworkSwipeGesture.decideDirection(
            totalDragX = -90f,
            totalDragY = 12f,
            containerWidthPx = 300f
        )
        assertEquals(ArtworkSwipeDirection.NEXT, result)
    }

    @Test
    fun rightSwipePastThresholdTriggersPrevious() {
        val result = ArtworkSwipeGesture.decideDirection(
            totalDragX = 90f,
            totalDragY = -10f,
            containerWidthPx = 300f
        )
        assertEquals(ArtworkSwipeDirection.PREVIOUS, result)
    }

    @Test
    fun swipeBelowThresholdReturnsNone() {
        val width = 300f // threshold = 66f
        assertEquals(
            ArtworkSwipeDirection.NONE,
            ArtworkSwipeGesture.decideDirection(totalDragX = -65.5f, totalDragY = 0f, containerWidthPx = width)
        )
        assertEquals(
            ArtworkSwipeDirection.NONE,
            ArtworkSwipeGesture.decideDirection(totalDragX = 65.5f, totalDragY = 0f, containerWidthPx = width)
        )
    }

    @Test
    fun thresholdScalesWithWidthAndClamps() {
        assertEquals(48f, ArtworkSwipeGesture.thresholdPx(100f), 0.001f)
        assertEquals(66f, ArtworkSwipeGesture.thresholdPx(300f), 0.001f)
        assertEquals(180f, ArtworkSwipeGesture.thresholdPx(1200f), 0.001f)
        assertTrue(ArtworkSwipeGesture.thresholdPx(0f).isInfinite())
        assertTrue(ArtworkSwipeGesture.thresholdPx(-50f).isInfinite())
    }

    @Test
    fun alreadyTriggeredGestureReturnsNone() {
        val result = ArtworkSwipeGesture.decideDirection(
            totalDragX = -150f,
            totalDragY = 0f,
            containerWidthPx = 300f,
            alreadyTriggered = true
        )
        assertEquals(ArtworkSwipeDirection.NONE, result)
    }

    @Test
    fun cancelledGestureReturnsNone() {
        val result = ArtworkSwipeGesture.decideDirection(
            totalDragX = 150f,
            totalDragY = 0f,
            containerWidthPx = 300f,
            cancelled = true
        )
        assertEquals(ArtworkSwipeDirection.NONE, result)
    }

    @Test
    fun verticalDominantDragIsIgnored() {
        val result = ArtworkSwipeGesture.decideDirection(
            totalDragX = -100f,
            totalDragY = 140f,
            containerWidthPx = 300f
        )
        assertEquals(ArtworkSwipeDirection.NONE, result)
    }

    @Test
    fun shouldCancelHorizontalGestureDetectsVerticalIntent() {
        assertFalse(ArtworkSwipeGesture.shouldCancelHorizontalGesture(totalDragX = 20f, totalDragY = 10f, touchSlopPx = 16f))
        assertFalse(ArtworkSwipeGesture.shouldCancelHorizontalGesture(totalDragX = 80f, totalDragY = 40f, touchSlopPx = 16f))
        assertTrue(ArtworkSwipeGesture.shouldCancelHorizontalGesture(totalDragX = 20f, totalDragY = 40f, touchSlopPx = 16f))
    }

    @Test
    fun nonFiniteOrInvalidInputsReturnNone() {
        assertEquals(
            ArtworkSwipeDirection.NONE,
            ArtworkSwipeGesture.decideDirection(Float.NaN, 0f, 300f)
        )
        assertEquals(
            ArtworkSwipeDirection.NONE,
            ArtworkSwipeGesture.decideDirection(-100f, Float.POSITIVE_INFINITY, 300f)
        )
        assertEquals(
            ArtworkSwipeDirection.NONE,
            ArtworkSwipeGesture.decideDirection(-100f, 0f, 0f)
        )
    }

    @Test
    fun clampDragOffsetXRespectsContainerBounds() {
        assertEquals(105f, ArtworkSwipeGesture.clampDragOffsetX(250f, 300f), 0.001f)
        assertEquals(-105f, ArtworkSwipeGesture.clampDragOffsetX(-250f, 300f), 0.001f)
        assertEquals(40f, ArtworkSwipeGesture.clampDragOffsetX(40f, 300f), 0.001f)
        assertEquals(0f, ArtworkSwipeGesture.clampDragOffsetX(40f, 0f), 0.001f)
    }
}
