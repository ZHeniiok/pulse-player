package com.pulse.player.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class CrossfadeTest {

    @Test
    fun normalizeSeconds_clampsToSupportedRange() {
        assertEquals(0, CrossfadeMath.normalizeSeconds(-5))
        assertEquals(0, CrossfadeMath.normalizeSeconds(0))
        assertEquals(6, CrossfadeMath.normalizeSeconds(6))
        assertEquals(12, CrossfadeMath.normalizeSeconds(12))
        assertEquals(12, CrossfadeMath.normalizeSeconds(30))
    }

    @Test
    fun equalPowerCurves_areComplementaryAndRespectInitialVolume() {
        val start = CrossfadeMath.computeGains(progress = 0f, baseVolume = 0.8f)
        assertEquals(0.8f, start.outgoing, 0.0001f)
        assertEquals(0f, start.incoming, 0.0001f)

        val mid = CrossfadeMath.computeGains(progress = 0.5f, baseVolume = 0.8f)
        val expectedMid = 0.8f * (sqrt(2.0) / 2.0).toFloat()
        assertEquals(expectedMid, mid.outgoing, 0.001f)
        assertEquals(expectedMid, mid.incoming, 0.001f)
        // Equal power: out^2 + in^2 == base^2
        assertEquals(0.64f, mid.outgoing * mid.outgoing + mid.incoming * mid.incoming, 0.001f)

        val end = CrossfadeMath.computeGains(progress = 1f, baseVolume = 0.8f)
        assertEquals(0f, end.outgoing, 0.0001f)
        assertEquals(0.8f, end.incoming, 0.0001f)
    }

    @Test
    fun computeFadeMediaMs_scalesWithPlaybackSpeedAndSkipsTooShortTracks() {
        // Off returns 0
        assertEquals(0L, CrossfadeMath.computeFadeMediaMs(0, 180_000L, 1.0f))

        // 1.0x speed, 5s crossfade -> 5000ms media
        assertEquals(5_000L, CrossfadeMath.computeFadeMediaMs(5, 180_000L, 1.0f))

        // 1.5x speed, 4s wall crossfade -> 6000ms media
        assertEquals(6_000L, CrossfadeMath.computeFadeMediaMs(4, 180_000L, 1.5f))

        // 0.5x speed, 4s wall crossfade -> 2000ms media
        assertEquals(2_000L, CrossfadeMath.computeFadeMediaMs(4, 180_000L, 0.5f))

        // Invalid/short track skipped
        assertEquals(0L, CrossfadeMath.computeFadeMediaMs(5, 0L, 1.0f))
        assertEquals(0L, CrossfadeMath.computeFadeMediaMs(5, 3_000L, 1.0f))
        assertEquals(0L, CrossfadeMath.computeFadeMediaMs(5, 9_000L, 1.0f))
        assertTrue(CrossfadeMath.isIncomingTooShort(8_000L, 5_000L))
        assertFalse(CrossfadeMath.isIncomingTooShort(12_000L, 5_000L))
        assertFalse(CrossfadeMath.isIncomingTooShort(-1L, 5_000L))
    }

    @Test
    fun computeProgressAndWakeDelay_respectSpeed() {
        assertEquals(0.5f, CrossfadeMath.computeProgress(177_500L, 175_000L, 5_000L), 0.0001f)
        assertEquals(0f, CrossfadeMath.computeProgress(170_000L, 175_000L, 5_000L), 0.0001f)
        assertEquals(1f, CrossfadeMath.computeProgress(185_000L, 175_000L, 5_000L), 0.0001f)

        // With 1.0x speed, fade starts at 95_000, preload starts at 92_500
        val delayBeforePreload = CrossfadeMath.computeNextWakeDelayMs(
            positionMs = 80_000L,
            durationMs = 100_000L,
            fadeMediaMs = 5_000L,
            speed = 1.0f,
            isPreloaded = false
        )
        assertEquals(12_500L, delayBeforePreload)

        // At 2.0x speed, same media gap takes half the wall-clock time
        val delayFast = CrossfadeMath.computeNextWakeDelayMs(
            positionMs = 80_000L,
            durationMs = 100_000L,
            fadeMediaMs = 5_000L,
            speed = 2.0f,
            isPreloaded = false
        )
        assertEquals(5_000L, delayFast)
    }

    @Test
    fun eligibility_skipsRepeatOneSameItemAndNonFileUris() {
        assertTrue(
            CrossfadeMath.isEligibleNextItem(
                currentIndex = 0,
                nextIndex = 1,
                currentMediaId = "a",
                nextMediaId = "b",
                isRepeatOne = false,
                nextUri = "file:///storage/emulated/0/Music/b.mp3"
            )
        )
        assertFalse(
            CrossfadeMath.isEligibleNextItem(
                currentIndex = 0,
                nextIndex = 1,
                currentMediaId = "a",
                nextMediaId = "b",
                isRepeatOne = true,
                nextUri = "file:///storage/emulated/0/Music/b.mp3"
            )
        )
        assertFalse(
            CrossfadeMath.isEligibleNextItem(
                currentIndex = 1,
                nextIndex = 1,
                currentMediaId = "a",
                nextMediaId = "b",
                isRepeatOne = false,
                nextUri = "file:///storage/emulated/0/Music/b.mp3"
            )
        )
        assertFalse(
            CrossfadeMath.isEligibleNextItem(
                currentIndex = 0,
                nextIndex = 1,
                currentMediaId = "same",
                nextMediaId = "same",
                isRepeatOne = false,
                nextUri = "file:///storage/emulated/0/Music/b.mp3"
            )
        )
        assertFalse(
            CrossfadeMath.isEligibleNextItem(
                currentIndex = 0,
                nextIndex = 1,
                currentMediaId = "a",
                nextMediaId = "b",
                isRepeatOne = false,
                nextUri = "https://example.com/b.mp3"
            )
        )
    }

    @Test
    fun canPromoteHelper_requiresFadingReadyPlayingMatchingIndexAndId() {
        assertTrue(
            CrossfadeMath.canPromoteHelper(
                phase = CrossfadePhase.FADING,
                newIndex = 2,
                newMediaId = "track-2",
                expectedNextIndex = 2,
                expectedNextMediaId = "track-2",
                helperReady = true,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        // Wrong phase
        assertFalse(
            CrossfadeMath.canPromoteHelper(
                phase = CrossfadePhase.PRELOADING,
                newIndex = 2,
                newMediaId = "track-2",
                expectedNextIndex = 2,
                expectedNextMediaId = "track-2",
                helperReady = true,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        // Helper not ready or not playing
        assertFalse(
            CrossfadeMath.canPromoteHelper(
                phase = CrossfadePhase.FADING,
                newIndex = 2,
                newMediaId = "track-2",
                expectedNextIndex = 2,
                expectedNextMediaId = "track-2",
                helperReady = false,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        assertFalse(
            CrossfadeMath.canPromoteHelper(
                phase = CrossfadePhase.FADING,
                newIndex = 2,
                newMediaId = "track-2",
                expectedNextIndex = 2,
                expectedNextMediaId = "track-2",
                helperReady = true,
                helperIsPlaying = false,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        // Mismatched helper index or mediaId
        assertFalse(
            CrossfadeMath.canPromoteHelper(
                phase = CrossfadePhase.FADING,
                newIndex = 2,
                newMediaId = "track-2",
                expectedNextIndex = 2,
                expectedNextMediaId = "track-2",
                helperReady = true,
                helperIsPlaying = true,
                helperCurrentIndex = 1,
                helperCurrentMediaId = "track-2"
            )
        )
        assertFalse(
            CrossfadeMath.canPromoteHelper(
                phase = CrossfadePhase.FADING,
                newIndex = 2,
                newMediaId = "track-2",
                expectedNextIndex = 2,
                expectedNextMediaId = "track-2",
                helperReady = true,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-other"
            )
        )
        // Mismatched incoming index or mediaId on primary transition
        assertFalse(
            CrossfadeMath.canPromoteHelper(
                phase = CrossfadePhase.FADING,
                newIndex = 3,
                newMediaId = "track-2",
                expectedNextIndex = 2,
                expectedNextMediaId = "track-2",
                helperReady = true,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        assertFalse(
            CrossfadeMath.canPromoteHelper(
                phase = CrossfadePhase.FADING,
                newIndex = 2,
                newMediaId = "track-3",
                expectedNextIndex = 2,
                expectedNextMediaId = "track-2",
                helperReady = true,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        // Null expectedNextMediaId allows index-only match
        assertTrue(
            CrossfadeMath.canPromoteHelper(
                phase = CrossfadePhase.FADING,
                newIndex = 2,
                newMediaId = "any-id",
                expectedNextIndex = 2,
                expectedNextMediaId = null,
                helperReady = true,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "any-id"
            )
        )
    }

    @Test
    fun promotionFlow_returnsBaseVolumeAndResetsStateToIdle() {
        val sm = CrossfadeStateMachine()
        assertTrue(
            sm.beginPreload(
                initialVolume = 0.7f,
                targetIndex = 2,
                targetMediaId = "track-2",
                fadeStartPosMs = 175_000L,
                fadeMediaDurationMs = 5_000L
            )
        )
        assertEquals(CrossfadePhase.PRELOADING, sm.phase)
        assertTrue(sm.beginFade())
        assertEquals(CrossfadePhase.FADING, sm.phase)

        // Wrong transition target is rejected without resetting state
        assertNull(
            sm.onAutoTransitionPromote(
                newIndex = 3,
                newMediaId = "track-3",
                helperReady = true,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        assertEquals(CrossfadePhase.FADING, sm.phase)

        // Matching natural AUTO transition promotes helper at baseVolume and resets to IDLE
        val targetVol = sm.onAutoTransitionPromote(
            newIndex = 2,
            newMediaId = "track-2",
            helperReady = true,
            helperIsPlaying = true,
            helperCurrentIndex = 2,
            helperCurrentMediaId = "track-2"
        )
        assertNotNull(targetVol)
        assertEquals(0.7f, targetVol!!, 0.0001f)
        assertEquals(CrossfadePhase.IDLE, sm.phase)
        assertEquals(-1, sm.expectedNextIndex)
        assertNull(sm.expectedNextMediaId)
    }

    @Test
    fun abort_alwaysRestoresInitialVolumeAndReleasesHelperWhenActive() {
        val sm = CrossfadeStateMachine()
        val idleAbort = sm.abort(CrossfadeAbortReason.PAUSE)
        assertFalse(idleAbort.wasActive)
        assertNull(idleAbort.restoreVolume)
        assertFalse(idleAbort.releaseHelper)

        val reasons = listOf(
            CrossfadeAbortReason.PAUSE,
            CrossfadeAbortReason.FOCUS_LOSS,
            CrossfadeAbortReason.SLEEP_TIMER,
            CrossfadeAbortReason.SEEK,
            CrossfadeAbortReason.SKIP,
            CrossfadeAbortReason.TIMELINE_CHANGED,
            CrossfadeAbortReason.SHUFFLE_CHANGED,
            CrossfadeAbortReason.REPEAT_CHANGED,
            CrossfadeAbortReason.ERROR,
            CrossfadeAbortReason.DISABLED
        )
        for (reason in reasons) {
            assertTrue(
                sm.beginPreload(
                    initialVolume = 0.85f,
                    targetIndex = 1,
                    targetMediaId = "next",
                    fadeStartPosMs = 95_000L,
                    fadeMediaDurationMs = 5_000L
                )
            )
            assertTrue(sm.beginFade())
            val res = sm.abort(reason)
            assertTrue(res.wasActive)
            assertEquals(0.85f, res.restoreVolume!!, 0.0001f)
            assertTrue(res.releaseHelper)
            assertEquals(CrossfadePhase.IDLE, sm.phase)
        }
    }

    @Test
    fun isStartTooLate_respectsMinOf250MsAndOneFifthFadeDuration() {
        assertEquals(0L, CrossfadeMath.maxStartLatenessMediaMs(0L))
        assertEquals(250L, CrossfadeMath.maxStartLatenessMediaMs(5_000L))
        assertEquals(200L, CrossfadeMath.maxStartLatenessMediaMs(1_000L))

        assertTrue(CrossfadeMath.isStartTooLate(10_000L, 10_000L, 0L))

        // Long fade (5000ms -> max lateness 250ms)
        assertFalse(CrossfadeMath.isStartTooLate(94_500L, 95_000L, 5_000L))
        assertFalse(CrossfadeMath.isStartTooLate(95_000L, 95_000L, 5_000L))
        assertFalse(CrossfadeMath.isStartTooLate(95_250L, 95_000L, 5_000L))
        assertTrue(CrossfadeMath.isStartTooLate(95_251L, 95_000L, 5_000L))

        // Short fade (1000ms -> max lateness 200ms)
        assertFalse(CrossfadeMath.isStartTooLate(99_200L, 99_000L, 1_000L))
        assertTrue(CrossfadeMath.isStartTooLate(99_201L, 99_000L, 1_000L))
    }

    @Test
    fun onAutoTransitionPromote_rejectsWrongIncomingOrHelperState() {
        val sm = CrossfadeStateMachine()
        assertTrue(
            sm.beginPreload(
                initialVolume = 0.8f,
                targetIndex = 2,
                targetMediaId = "track-2",
                fadeStartPosMs = 95_000L,
                fadeMediaDurationMs = 5_000L
            )
        )
        assertTrue(sm.beginFade())

        // Matching index, wrong mediaId
        assertNull(
            sm.onAutoTransitionPromote(
                newIndex = 2,
                newMediaId = "track-other",
                helperReady = true,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        // Wrong index, matching mediaId
        assertNull(
            sm.onAutoTransitionPromote(
                newIndex = 3,
                newMediaId = "track-2",
                helperReady = true,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        // Helper not ready
        assertNull(
            sm.onAutoTransitionPromote(
                newIndex = 2,
                newMediaId = "track-2",
                helperReady = false,
                helperIsPlaying = true,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        // Helper not playing
        assertNull(
            sm.onAutoTransitionPromote(
                newIndex = 2,
                newMediaId = "track-2",
                helperReady = true,
                helperIsPlaying = false,
                helperCurrentIndex = 2,
                helperCurrentMediaId = "track-2"
            )
        )
        assertEquals(CrossfadePhase.FADING, sm.phase)
    }
}
