package com.pulse.player.player

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

data class CrossfadeGains(
    val outgoing: Float,
    val incoming: Float
)

enum class CrossfadePhase {
    IDLE,
    PRELOADING,
    FADING
}

enum class CrossfadeAbortReason {
    PAUSE,
    FOCUS_LOSS,
    SLEEP_TIMER,
    SEEK,
    SKIP,
    TIMELINE_CHANGED,
    SHUFFLE_CHANGED,
    REPEAT_CHANGED,
    ERROR,
    DISABLED,
    UNAVAILABLE,
    RELEASE
}

data class CrossfadeAbortResult(
    val wasActive: Boolean,
    val restoreVolume: Float?,
    val releaseHelper: Boolean,
    val reason: CrossfadeAbortReason
)

/**
 * Pure Kotlin math and eligibility logic for overlapping local audio crossfade.
 */
object CrossfadeMath {
    const val MIN_DURATION_SECONDS = 0
    const val MAX_DURATION_SECONDS = 12
    const val DEFAULT_DURATION_SECONDS = 0

    const val PRELOAD_LEAD_MS = 2_500L
    const val RAMP_TICK_MS = 33L
    const val MIN_TRACK_DURATION_MS = 4_000L
    const val MAX_START_LATENESS_MEDIA_MS = 250L
    const val MAX_START_LATENESS_FRACTION_DIVISOR = 5L

    fun normalizeSeconds(seconds: Int): Int =
        seconds.coerceIn(MIN_DURATION_SECONDS, MAX_DURATION_SECONDS)

    fun normalizeSpeed(speed: Float): Float =
        if (speed.isFinite() && speed > 0f) speed else 1f

    fun normalizeVolume(volume: Float): Float =
        if (volume.isFinite()) volume.coerceIn(0f, 1f) else 1f

    /**
     * Equal-power fade-out gain in [0f, 1f] for normalized progress in [0f, 1f].
     */
    fun fadeOutFactor(progress: Float): Float {
        val p = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
        return cos(p * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Equal-power fade-in gain in [0f, 1f] for normalized progress in [0f, 1f].
     */
    fun fadeInFactor(progress: Float): Float {
        val p = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
        return sin(p * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Complementary equal-power gains scaled by [baseVolume].
     */
    fun computeGains(progress: Float, baseVolume: Float): CrossfadeGains {
        val base = normalizeVolume(baseVolume)
        return CrossfadeGains(
            outgoing = base * fadeOutFactor(progress),
            incoming = base * fadeInFactor(progress)
        )
    }

    /**
     * Converts configured wall-clock crossfade duration to media-timeline milliseconds
     * for the given playback [speed]. Returns 0 when disabled or when track is too short.
     */
    fun computeFadeMediaMs(
        configuredSeconds: Int,
        trackDurationMs: Long,
        speed: Float
    ): Long {
        val secs = normalizeSeconds(configuredSeconds)
        if (secs <= 0 || trackDurationMs <= 0L) return 0L
        if (trackDurationMs < MIN_TRACK_DURATION_MS) return 0L
        val safeSpeed = normalizeSpeed(speed)
        val desiredMediaMs = (secs * 1_000.0 * safeSpeed).roundToLong()
        if (desiredMediaMs <= 0L) return 0L
        // Skip if track isn't long enough for non-overlapping fade-in and fade-out.
        if (trackDurationMs < desiredMediaMs * 2L) return 0L
        return desiredMediaMs
    }

    /**
     * Returns true if the incoming track duration (when known > 0) is too short
     * for the requested [fadeMediaMs].
     */
    fun isIncomingTooShort(incomingDurationMs: Long, fadeMediaMs: Long): Boolean {
        if (incomingDurationMs <= 0L) return false
        return incomingDurationMs < MIN_TRACK_DURATION_MS || incomingDurationMs < fadeMediaMs * 2L
    }

    fun preloadLeadMediaMs(speed: Float): Long =
        (PRELOAD_LEAD_MS * normalizeSpeed(speed)).roundToLong()

    fun remainingWallMs(remainingMediaMs: Long, speed: Float): Long {
        if (remainingMediaMs <= 0L) return 0L
        return (remainingMediaMs / normalizeSpeed(speed)).roundToLong().coerceAtLeast(0L)
    }

    fun computeProgress(currentPositionMs: Long, fadeStartPosMs: Long, fadeMediaMs: Long): Float {
        if (fadeMediaMs <= 0L) return 1f
        return ((currentPositionMs - fadeStartPosMs).toFloat() / fadeMediaMs.toFloat())
            .coerceIn(0f, 1f)
    }

    /**
     * Maximum allowed lateness in media ms past [fadeStartPosMs] before skipping
     * the crossfade overlap to avoid a sudden volume jump.
     */
    fun maxStartLatenessMediaMs(fadeMediaMs: Long): Long {
        if (fadeMediaMs <= 0L) return 0L
        return minOf(MAX_START_LATENESS_MEDIA_MS, fadeMediaMs / MAX_START_LATENESS_FRACTION_DIVISOR)
    }

    /**
     * Returns true if [currentPositionMs] is too far past [fadeStartPosMs] to start
     * an overlap cleanly, i.e. lateness > min(250ms media, fadeMediaMs / 5).
     */
    fun isStartTooLate(
        currentPositionMs: Long,
        fadeStartPosMs: Long,
        fadeMediaMs: Long
    ): Boolean {
        if (fadeMediaMs <= 0L) return true
        val latenessMs = currentPositionMs - fadeStartPosMs
        if (latenessMs <= 0L) return false
        return latenessMs > maxStartLatenessMediaMs(fadeMediaMs)
    }

    /**
     * Pure matching guard verifying whether the currently playing helper player can be
     * seamlessly promoted to become the new primary player on a natural AUTO transition.
     */
    fun canPromoteHelper(
        phase: CrossfadePhase,
        newIndex: Int,
        newMediaId: String?,
        expectedNextIndex: Int,
        expectedNextMediaId: String?,
        helperReady: Boolean,
        helperIsPlaying: Boolean,
        helperCurrentIndex: Int,
        helperCurrentMediaId: String?
    ): Boolean {
        if (phase != CrossfadePhase.FADING) return false
        if (!helperReady || !helperIsPlaying) return false
        if (expectedNextIndex < 0) return false
        if (newIndex != expectedNextIndex) return false
        if (helperCurrentIndex != expectedNextIndex) return false
        if (expectedNextMediaId != null) {
            if (newMediaId != expectedNextMediaId) return false
            if (helperCurrentMediaId != expectedNextMediaId) return false
        }
        return true
    }

    /**
     * Computes delay in wall-clock ms until the controller should wake up next.
     * Returns null if no wakeup should be scheduled.
     */
    fun computeNextWakeDelayMs(
        positionMs: Long,
        durationMs: Long,
        fadeMediaMs: Long,
        speed: Float,
        isPreloaded: Boolean
    ): Long? {
        if (durationMs <= 0L || fadeMediaMs <= 0L) return null
        val fadeStartMs = durationMs - fadeMediaMs
        if (positionMs >= fadeStartMs) return 0L
        val preloadStartMs = (fadeStartMs - preloadLeadMediaMs(speed)).coerceAtLeast(0L)
        return if (!isPreloaded && positionMs < preloadStartMs) {
            remainingWallMs(preloadStartMs - positionMs, speed).coerceAtLeast(RAMP_TICK_MS)
        } else {
            remainingWallMs(fadeStartMs - positionMs, speed).coerceAtLeast(RAMP_TICK_MS)
        }
    }

    fun isLocalFileUri(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val trimmed = uriString.trim()
        return trimmed.startsWith("file://", ignoreCase = true) && trimmed.length > "file://".length
    }

    fun isEligibleNextItem(
        currentIndex: Int,
        nextIndex: Int,
        currentMediaId: String?,
        nextMediaId: String?,
        isRepeatOne: Boolean,
        nextUri: String?
    ): Boolean {
        if (isRepeatOne) return false
        if (nextIndex < 0 || nextIndex == currentIndex) return false
        if (!currentMediaId.isNullOrEmpty() && currentMediaId == nextMediaId) return false
        if (!isLocalFileUri(nextUri)) return false
        return true
    }
}

/**
 * Pure Kotlin state machine tracking crossfade lifecycle, natural AUTO transition
 * helper promotion matching, and safe volume restoration on abort.
 */
class CrossfadeStateMachine {
    var phase: CrossfadePhase = CrossfadePhase.IDLE
        private set

    var baseVolume: Float = 1f
        private set

    var expectedNextIndex: Int = -1
        private set

    var expectedNextMediaId: String? = null
        private set

    var fadeStartPositionMs: Long = 0L
        private set

    var fadeMediaMs: Long = 0L
        private set

    val isActive: Boolean
        get() = phase != CrossfadePhase.IDLE

    fun beginPreload(
        initialVolume: Float,
        targetIndex: Int,
        targetMediaId: String?,
        fadeStartPosMs: Long,
        fadeMediaDurationMs: Long
    ): Boolean {
        if (phase != CrossfadePhase.IDLE) return false
        val normalizedVol = CrossfadeMath.normalizeVolume(initialVolume)
        if (normalizedVol <= 0f || targetIndex < 0 || fadeMediaDurationMs <= 0L) return false
        baseVolume = normalizedVol
        expectedNextIndex = targetIndex
        expectedNextMediaId = targetMediaId
        fadeStartPositionMs = fadeStartPosMs
        fadeMediaMs = fadeMediaDurationMs
        phase = CrossfadePhase.PRELOADING
        return true
    }

    fun beginFade(): Boolean {
        if (phase != CrossfadePhase.PRELOADING) return false
        phase = CrossfadePhase.FADING
        return true
    }

    /**
     * Handles a natural AUTO transition on the primary player.
     * Returns the base volume to keep the promoted helper at when all matching
     * guards succeed (and resets the state machine to [CrossfadePhase.IDLE]),
     * otherwise returns null leaving state unchanged for abort handling.
     */
    fun onAutoTransitionPromote(
        newIndex: Int,
        newMediaId: String?,
        helperReady: Boolean,
        helperIsPlaying: Boolean,
        helperCurrentIndex: Int,
        helperCurrentMediaId: String?
    ): Float? {
        if (!CrossfadeMath.canPromoteHelper(
                phase = phase,
                newIndex = newIndex,
                newMediaId = newMediaId,
                expectedNextIndex = expectedNextIndex,
                expectedNextMediaId = expectedNextMediaId,
                helperReady = helperReady,
                helperIsPlaying = helperIsPlaying,
                helperCurrentIndex = helperCurrentIndex,
                helperCurrentMediaId = helperCurrentMediaId
            )
        ) {
            return null
        }
        val targetVolume = baseVolume
        reset()
        return targetVolume
    }

    fun abort(reason: CrossfadeAbortReason): CrossfadeAbortResult {
        if (phase == CrossfadePhase.IDLE) {
            return CrossfadeAbortResult(
                wasActive = false,
                restoreVolume = null,
                releaseHelper = false,
                reason = reason
            )
        }
        val restoreVol = baseVolume
        val shouldReleaseHelper = phase == CrossfadePhase.PRELOADING ||
            phase == CrossfadePhase.FADING
        reset()
        return CrossfadeAbortResult(
            wasActive = true,
            restoreVolume = restoreVol,
            releaseHelper = shouldReleaseHelper,
            reason = reason
        )
    }

    fun reset() {
        phase = CrossfadePhase.IDLE
        expectedNextIndex = -1
        expectedNextMediaId = null
        fadeStartPositionMs = 0L
        fadeMediaMs = 0L
    }
}
