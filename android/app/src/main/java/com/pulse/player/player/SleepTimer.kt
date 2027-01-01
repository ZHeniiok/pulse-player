package com.pulse.player.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Abstraction for one-shot delayed execution so [SleepTimerController] can be unit-tested
 * deterministically on the JVM without Android framework mocks or real-time sleeps.
 */
interface SleepTimerScheduler {
    fun schedule(delayMs: Long, action: () -> Unit): Cancellable

    fun interface Cancellable {
        fun cancel()
    }
}

/**
 * Pure Kotlin sleep timer state machine operating on a single thread (main thread in production).
 *
 * Uses a monotonic [elapsedRealtime]-style deadline rather than permanent polling so the timer
 * remains accurate across device doze/sleep when combined with [recheck].
 */
class SleepTimerController(
    private val nowElapsedMs: () -> Long,
    private val scheduler: SleepTimerScheduler
) {
    private val _deadlineElapsedMs = MutableStateFlow<Long?>(null)
    val deadlineElapsedMs: StateFlow<Long?> = _deadlineElapsedMs.asStateFlow()

    val isActive: Boolean
        get() = _deadlineElapsedMs.value != null

    var expiryCount: Long = 0L
        private set

    private var scheduledTask: SleepTimerScheduler.Cancellable? = null
    private var generation: Long = 0L
    private var attachedOwner: Any? = null
    private var onExpire: (() -> Unit)? = null
    private var onStateChanged: ((Boolean) -> Unit)? = null

    fun attach(
        owner: Any,
        onExpire: () -> Unit,
        onStateChanged: (active: Boolean) -> Unit
    ) {
        attachedOwner = owner
        this.onExpire = onExpire
        this.onStateChanged = onStateChanged
        onStateChanged(isActive)
        recheck()
    }

    fun detach(owner: Any) {
        if (attachedOwner === owner) {
            attachedOwner = null
            onExpire = null
            onStateChanged = null
        }
    }

    fun startMinutes(minutes: Int): Boolean {
        if (minutes !in MIN_MINUTES..MAX_MINUTES) return false
        return startDurationMs(minutes.toLong() * MS_PER_MINUTE)
    }

    fun startDurationMs(durationMs: Long): Boolean {
        if (durationMs <= 0L) return false
        cancelScheduledOnly()
        val token = ++generation
        val deadline = nowElapsedMs() + durationMs
        _deadlineElapsedMs.value = deadline
        scheduleForToken(token, durationMs)
        onStateChanged?.invoke(true)
        return true
    }

    fun cancel(): Boolean {
        val wasActive = _deadlineElapsedMs.value != null
        generation++
        cancelScheduledOnly()
        if (wasActive) {
            _deadlineElapsedMs.value = null
            onStateChanged?.invoke(false)
        }
        return wasActive
    }

    /**
     * Re-evaluates the active deadline against [nowElapsedMs].
     *
     * Call this when playback starts/resumes or the process wakes from sleep. If the deadline
     * has already passed, expires immediately once; otherwise reschedules the one-shot delay
     * to match the exact remaining time.
     *
     * @return true if the timer expired during this recheck.
     */
    fun recheck(): Boolean {
        val deadline = _deadlineElapsedMs.value ?: return false
        val remaining = deadline - nowElapsedMs()
        return if (remaining <= 0L) {
            expireNow()
            true
        } else {
            cancelScheduledOnly()
            val token = ++generation
            scheduleForToken(token, remaining)
            false
        }
    }

    fun canResumePreview(snapshot: Long): Boolean {
        recheck()
        return expiryCount == snapshot
    }

    private fun scheduleForToken(token: Long, delayMs: Long) {
        scheduledTask = scheduler.schedule(delayMs.coerceAtLeast(1L)) {
            onScheduledFire(token)
        }
    }

    private fun onScheduledFire(token: Long) {
        if (token != generation) return
        val deadline = _deadlineElapsedMs.value ?: return
        val remaining = deadline - nowElapsedMs()
        if (remaining > 0L) {
            // Scheduler woke slightly early (e.g. uptime vs elapsed drift); wait the exact remainder.
            scheduleForToken(token, remaining)
        } else {
            expireNow()
        }
    }

    private fun expireNow() {
        generation++
        expiryCount++
        cancelScheduledOnly()
        _deadlineElapsedMs.value = null
        onStateChanged?.invoke(false)
        onExpire?.invoke()
    }

    private fun cancelScheduledOnly() {
        scheduledTask?.cancel()
        scheduledTask = null
    }

    companion object {
        const val MIN_MINUTES = 1
        const val MAX_MINUTES = 180
        const val MS_PER_MINUTE = 60_000L
        val PRESET_MINUTES = listOf(5, 15, 30, 45, 60)

        fun parseCustomMinutes(raw: String): Int? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || !trimmed.all { it.isDigit() }) return null
            val parsed = trimmed.toIntOrNull() ?: return null
            return parsed.takeIf { it in MIN_MINUTES..MAX_MINUTES }
        }

        fun remainingMs(deadlineElapsedMs: Long?, nowElapsedMs: Long): Long {
            if (deadlineElapsedMs == null) return 0L
            return (deadlineElapsedMs - nowElapsedMs).coerceAtLeast(0L)
        }

        /**
         * Formats a remaining duration in milliseconds as `M:SS` or `H:MM:SS`,
         * rounding up partial seconds so an active timer never shows `0:00` before expiring.
         */
        fun formatRemaining(remainingMs: Long): String {
            if (remainingMs <= 0L) return ""
            val totalSeconds = (remainingMs + 999L) / 1000L
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                "%d:%02d:%02d".format(hours, minutes, seconds)
            } else {
                "%d:%02d".format(minutes, seconds)
            }
        }
    }
}

private class MainHandlerScheduler : SleepTimerScheduler {
    private val handler = Handler(Looper.getMainLooper())

    override fun schedule(delayMs: Long, action: () -> Unit): SleepTimerScheduler.Cancellable {
        val runnable = Runnable { action() }
        handler.postDelayed(runnable, delayMs)
        return SleepTimerScheduler.Cancellable {
            handler.removeCallbacks(runnable)
        }
    }
}

/**
 * Shared process-wide sleep timer bound to the main thread.
 * No Activity references are held; [PulsePlaybackService] attaches for playback pause & wake mode.
 */
object PulseSleepTimer {
    private val controller = SleepTimerController(
        nowElapsedMs = SystemClock::elapsedRealtime,
        scheduler = MainHandlerScheduler()
    )

    val deadlineElapsedMs: StateFlow<Long?> = controller.deadlineElapsedMs

    val isActive: Boolean
        get() = controller.isActive

    val expiryCount: Long
        get() = controller.expiryCount

    fun attach(
        owner: Any,
        onExpire: () -> Unit,
        onStateChanged: (active: Boolean) -> Unit
    ) {
        controller.attach(owner, onExpire, onStateChanged)
    }

    fun detach(owner: Any) {
        controller.detach(owner)
    }

    fun startMinutes(minutes: Int): Boolean = controller.startMinutes(minutes)

    fun cancel(): Boolean = controller.cancel()

    fun recheck(): Boolean = controller.recheck()

    fun canResumePreview(snapshot: Long): Boolean = controller.canResumePreview(snapshot)

    fun remainingMs(deadlineElapsedMs: Long?): Long =
        SleepTimerController.remainingMs(deadlineElapsedMs, SystemClock.elapsedRealtime())

    fun formatRemaining(remainingMs: Long): String =
        SleepTimerController.formatRemaining(remainingMs)
}
