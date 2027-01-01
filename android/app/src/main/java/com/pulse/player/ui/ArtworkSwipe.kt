package com.pulse.player.ui

import kotlin.math.abs

enum class ArtworkSwipeDirection {
    NONE,
    PREVIOUS,
    NEXT
}

/**
 * Pure decision logic for horizontal album-art swipe gestures.
 * Swipe left -> NEXT, swipe right -> PREVIOUS.
 */
object ArtworkSwipeGesture {
    const val THRESHOLD_FRACTION = 0.22f
    const val MIN_THRESHOLD_PX = 48f
    const val MAX_THRESHOLD_PX = 180f
    const val VERTICAL_DOMINANCE_RATIO = 1.25f
    const val MAX_DRAG_FRACTION = 0.35f

    fun thresholdPx(containerWidthPx: Float): Float {
        if (!containerWidthPx.isFinite() || containerWidthPx <= 0f) {
            return Float.POSITIVE_INFINITY
        }
        return (containerWidthPx * THRESHOLD_FRACTION).coerceIn(MIN_THRESHOLD_PX, MAX_THRESHOLD_PX)
    }

    fun shouldCancelHorizontalGesture(
        totalDragX: Float,
        totalDragY: Float,
        touchSlopPx: Float
    ): Boolean {
        if (!totalDragX.isFinite() || !totalDragY.isFinite() || !touchSlopPx.isFinite()) {
            return true
        }
        val absY = abs(totalDragY)
        if (absY <= touchSlopPx.coerceAtLeast(0f)) {
            return false
        }
        return absY > abs(totalDragX) * VERTICAL_DOMINANCE_RATIO
    }

    fun decideDirection(
        totalDragX: Float,
        totalDragY: Float,
        containerWidthPx: Float,
        alreadyTriggered: Boolean = false,
        cancelled: Boolean = false
    ): ArtworkSwipeDirection {
        if (alreadyTriggered || cancelled) return ArtworkSwipeDirection.NONE
        if (!totalDragX.isFinite() || !totalDragY.isFinite()) return ArtworkSwipeDirection.NONE
        val threshold = thresholdPx(containerWidthPx)
        if (!threshold.isFinite()) return ArtworkSwipeDirection.NONE

        val absX = abs(totalDragX)
        val absY = abs(totalDragY)
        if (absY > absX * VERTICAL_DOMINANCE_RATIO) {
            return ArtworkSwipeDirection.NONE
        }
        if (absX < threshold) {
            return ArtworkSwipeDirection.NONE
        }
        return if (totalDragX < 0f) {
            ArtworkSwipeDirection.NEXT
        } else {
            ArtworkSwipeDirection.PREVIOUS
        }
    }

    fun clampDragOffsetX(rawDragX: Float, containerWidthPx: Float): Float {
        if (!rawDragX.isFinite() || !containerWidthPx.isFinite() || containerWidthPx <= 0f) {
            return 0f
        }
        val maxOffset = (containerWidthPx * MAX_DRAG_FRACTION).coerceAtLeast(1f)
        return rawDragX.coerceIn(-maxOffset, maxOffset)
    }
}
