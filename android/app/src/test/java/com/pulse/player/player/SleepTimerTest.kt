package com.pulse.player.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {

    private class FakeClock(var nowMs: Long = 10_000L)

    private class FakeScheduler(private val clock: FakeClock) : SleepTimerScheduler {
        data class Entry(
            val triggerAtMs: Long,
            val action: () -> Unit,
            var cancelled: Boolean = false
        )

        val entries = mutableListOf<Entry>()

        override fun schedule(delayMs: Long, action: () -> Unit): SleepTimerScheduler.Cancellable {
            val entry = Entry(clock.nowMs + delayMs, action)
            entries += entry
            return SleepTimerScheduler.Cancellable { entry.cancelled = true }
        }

        fun advanceTo(targetMs: Long) {
            clock.nowMs = targetMs
            val snapshot = entries.filter { !it.cancelled && it.triggerAtMs <= targetMs }
            snapshot.forEach { entry ->
                if (!entry.cancelled) {
                    entry.cancelled = true
                    entry.action()
                }
            }
        }

        fun fireEarliestRaw() {
            val next = entries.firstOrNull { !it.cancelled } ?: return
            next.cancelled = true
            next.action()
        }
    }

    @Test
    fun startSetsDeadlineAndExpiresExactlyOnce() {
        val clock = FakeClock(5_000L)
        val scheduler = FakeScheduler(clock)
        val controller = SleepTimerController(clock::nowMs, scheduler)
        var expireCount = 0
        val activeStates = mutableListOf<Boolean>()
        val owner = Any()

        controller.attach(owner, onExpire = { expireCount++ }, onStateChanged = { activeStates += it })
        assertTrue(controller.startMinutes(5))
        assertEquals(5_000L + 5 * 60_000L, controller.deadlineElapsedMs.value)

        scheduler.advanceTo(5_000L + 5 * 60_000L - 1L)
        assertEquals(0, expireCount)
        assertTrue(controller.isActive)

        scheduler.advanceTo(5_000L + 5 * 60_000L)
        assertEquals(1, expireCount)
        assertNull(controller.deadlineElapsedMs.value)
        assertFalse(controller.isActive)
        assertEquals(listOf(false, true, false), activeStates)

        // Rechecking after expiry must not fire again.
        assertFalse(controller.recheck())
        assertEquals(1, expireCount)
    }

    @Test
    fun cancelPreventsExpiryAndClearsDeadline() {
        val clock = FakeClock(1_000L)
        val scheduler = FakeScheduler(clock)
        val controller = SleepTimerController(clock::nowMs, scheduler)
        var expireCount = 0
        controller.attach(Any(), onExpire = { expireCount++ }, onStateChanged = {})

        assertTrue(controller.startMinutes(15))
        assertTrue(controller.cancel())
        assertNull(controller.deadlineElapsedMs.value)
        assertFalse(controller.cancel())

        scheduler.advanceTo(1_000L + 60 * 60_000L)
        assertEquals(0, expireCount)
    }

    @Test
    fun replaceCancelsPreviousTimerAndUsesNewDeadline() {
        val clock = FakeClock(0L)
        val scheduler = FakeScheduler(clock)
        val controller = SleepTimerController(clock::nowMs, scheduler)
        var expireCount = 0
        controller.attach(Any(), onExpire = { expireCount++ }, onStateChanged = {})

        assertTrue(controller.startMinutes(5))
        val firstEntry = scheduler.entries.first()

        clock.nowMs = 60_000L
        assertTrue(controller.startMinutes(30))
        assertTrue(firstEntry.cancelled)
        assertEquals(60_000L + 30 * 60_000L, controller.deadlineElapsedMs.value)

        // Old deadline passes without expiring.
        scheduler.advanceTo(5 * 60_000L)
        assertEquals(0, expireCount)
        assertTrue(controller.isActive)

        // New deadline expires once.
        scheduler.advanceTo(60_000L + 30 * 60_000L)
        assertEquals(1, expireCount)
        assertFalse(controller.isActive)
    }

    @Test
    fun earlyWakeReschedulesAndRecheckExpiresAfterSleep() {
        val clock = FakeClock(0L)
        val scheduler = FakeScheduler(clock)
        val controller = SleepTimerController(clock::nowMs, scheduler)
        var expireCount = 0
        controller.attach(Any(), onExpire = { expireCount++ }, onStateChanged = {})

        assertTrue(controller.startMinutes(10))
        // Scheduler fires 2 seconds early: must reschedule instead of expiring.
        clock.nowMs = 10 * 60_000L - 2_000L
        scheduler.fireEarliestRaw()
        assertEquals(0, expireCount)
        assertTrue(controller.isActive)

        // Device sleeps past the deadline and resumes playback: recheck expires immediately once.
        clock.nowMs = 10 * 60_000L + 30_000L
        assertTrue(controller.recheck())
        assertEquals(1, expireCount)
        assertNull(controller.deadlineElapsedMs.value)
    }

    @Test
    fun detachStopsCallbacksWithoutCrash() {
        val clock = FakeClock(0L)
        val scheduler = FakeScheduler(clock)
        val controller = SleepTimerController(clock::nowMs, scheduler)
        val owner = Any()
        var expireCount = 0
        controller.attach(owner, onExpire = { expireCount++ }, onStateChanged = {})

        assertTrue(controller.startMinutes(5))
        controller.detach(owner)

        scheduler.advanceTo(5 * 60_000L)
        assertEquals(0, expireCount)
        assertNull(controller.deadlineElapsedMs.value)
    }

    @Test
    fun boundsValidationRejectsOutOfRangeValues() {
        val clock = FakeClock(0L)
        val scheduler = FakeScheduler(clock)
        val controller = SleepTimerController(clock::nowMs, scheduler)

        assertFalse(controller.startMinutes(0))
        assertFalse(controller.startMinutes(-10))
        assertFalse(controller.startMinutes(181))
        assertNull(controller.deadlineElapsedMs.value)

        assertTrue(controller.startMinutes(1))
        assertEquals(60_000L, controller.deadlineElapsedMs.value)
        assertTrue(controller.startMinutes(180))
        assertEquals(180 * 60_000L, controller.deadlineElapsedMs.value)

        assertNull(SleepTimerController.parseCustomMinutes(""))
        assertNull(SleepTimerController.parseCustomMinutes("0"))
        assertNull(SleepTimerController.parseCustomMinutes("181"))
        assertNull(SleepTimerController.parseCustomMinutes("-5"))
        assertNull(SleepTimerController.parseCustomMinutes("12a"))
        assertEquals(1, SleepTimerController.parseCustomMinutes("1"))
        assertEquals(45, SleepTimerController.parseCustomMinutes(" 45 "))
        assertEquals(180, SleepTimerController.parseCustomMinutes("180"))
    }

    @Test
    fun formattingRoundsUpSecondsAndHandlesHours() {
        assertEquals("", SleepTimerController.formatRemaining(0L))
        assertEquals("", SleepTimerController.formatRemaining(-500L))
        assertEquals("0:01", SleepTimerController.formatRemaining(1L))
        assertEquals("0:01", SleepTimerController.formatRemaining(1_000L))
        assertEquals("0:02", SleepTimerController.formatRemaining(1_001L))
        assertEquals("5:00", SleepTimerController.formatRemaining(5 * 60_000L))
        assertEquals("59:59", SleepTimerController.formatRemaining(3_599_000L))
        assertEquals("1:00:00", SleepTimerController.formatRemaining(3_600_000L))
        assertEquals("1:01:05", SleepTimerController.formatRemaining(3_665_000L))
        assertEquals("3:00:00", SleepTimerController.formatRemaining(180 * 60_000L))
    }

    @Test
    fun expiryDuringPreviewBlocksResume() {
        val clock = FakeClock(0L)
        val scheduler = FakeScheduler(clock)
        val controller = SleepTimerController(clock::nowMs, scheduler)
        var expireCallbacks = 0
        controller.attach(Any(), onExpire = { expireCallbacks++ }, onStateChanged = {})

        assertTrue(controller.startMinutes(5))
        val snapshot = controller.expiryCount
        assertEquals(0L, snapshot)

        // Timer expires via scheduled callback while preview is playing.
        scheduler.advanceTo(5 * 60_000L)
        assertEquals(1, expireCallbacks)
        assertEquals(1L, controller.expiryCount)
        assertFalse(controller.canResumePreview(snapshot))

        // Overdue deadline without scheduled fire yet: canResumePreview calls recheck and blocks resume.
        assertTrue(controller.startMinutes(10))
        val secondSnapshot = controller.expiryCount
        assertEquals(1L, secondSnapshot)
        clock.nowMs = 5 * 60_000L + 10 * 60_000L + 1_000L
        assertFalse(controller.canResumePreview(secondSnapshot))
        assertEquals(2, expireCallbacks)
        assertEquals(2L, controller.expiryCount)
        assertNull(controller.deadlineElapsedMs.value)
    }

    @Test
    fun cancellationDuringPreviewAllowsResume() {
        val clock = FakeClock(0L)
        val scheduler = FakeScheduler(clock)
        val controller = SleepTimerController(clock::nowMs, scheduler)
        var expireCallbacks = 0
        controller.attach(Any(), onExpire = { expireCallbacks++ }, onStateChanged = {})

        assertTrue(controller.startMinutes(5))
        val snapshot = controller.expiryCount

        assertTrue(controller.cancel())
        assertEquals(snapshot, controller.expiryCount)

        clock.nowMs = 10 * 60_000L
        assertTrue(controller.canResumePreview(snapshot))
        assertEquals(0, expireCallbacks)
        assertEquals(snapshot, controller.expiryCount)
    }
}
