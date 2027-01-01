package com.pulse.player.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsDisplayTest {

    @Test
    fun formatDurationWithSeconds_handlesZeroNegativeMinutesAndHours() {
        assertEquals("0:00", StatsDisplay.formatDurationWithSeconds(-5_000L))
        assertEquals("0:00", StatsDisplay.formatDurationWithSeconds(0L))
        assertEquals("0:00", StatsDisplay.formatDurationWithSeconds(999L))
        assertEquals("0:05", StatsDisplay.formatDurationWithSeconds(5_000L))
        assertEquals("0:59", StatsDisplay.formatDurationWithSeconds(59_999L))
        assertEquals("2:05", StatsDisplay.formatDurationWithSeconds(125_000L))
        assertEquals("59:59", StatsDisplay.formatDurationWithSeconds(3_599_000L))
        assertEquals("1:00:00", StatsDisplay.formatDurationWithSeconds(3_600_000L))
        assertEquals("1:02:05", StatsDisplay.formatDurationWithSeconds(3_725_000L))
        assertEquals("12:34:56", StatsDisplay.formatDurationWithSeconds(45_296_000L))
    }

    @Test
    fun groupDailyTotals_handlesEmptyAndSmallRanges() {
        assertTrue(StatsDisplay.groupDailyTotals(emptyList(), maxBuckets = 12).isEmpty())
        assertTrue(StatsDisplay.groupDailyTotals(sampleDays(7), maxBuckets = 0).isEmpty())

        val sevenDays = sampleDays(7)
        val buckets = StatsDisplay.groupDailyTotals(sevenDays, maxBuckets = 12)
        assertEquals(7, buckets.size)
        buckets.forEachIndexed { index, bucket ->
            assertEquals(sevenDays[index].dayKey, bucket.startDayKey)
            assertEquals(sevenDays[index].dayKey, bucket.endDayKey)
            assertEquals(sevenDays[index].listenedMs, bucket.listenedMs)
            assertEquals(1, bucket.dayCount)
        }
    }

    @Test
    fun groupDailyTotals_groups30DaysEvenly() {
        val days = sampleDays(30)
        val buckets = StatsDisplay.groupDailyTotals(days, maxBuckets = 10)
        assertEquals(10, buckets.size)
        assertEquals(days.sumOf { it.listenedMs }, buckets.sumOf { it.listenedMs })
        assertEquals(30, buckets.sumOf { it.dayCount })
        assertEquals(days.first().dayKey, buckets.first().startDayKey)
        assertEquals(days.last().dayKey, buckets.last().endDayKey)
        assertTrue(buckets.all { it.dayCount == 3 })
    }

    @Test
    fun groupDailyTotals_groups365DaysWithBalancedBucketsAndClampsNegativeValues() {
        val days = (0 until 365).map { idx ->
            DailyTotal(
                dayKey = "2026-%02d-%02d".format((idx / 31) + 1, (idx % 31) + 1),
                listenedMs = if (idx == 0) -1_000L else (idx * 1_000L)
            )
        }
        val expectedSum = days.sumOf { it.listenedMs.coerceAtLeast(0L) }
        val buckets = StatsDisplay.groupDailyTotals(days, maxBuckets = 12)

        assertEquals(12, buckets.size)
        assertEquals(expectedSum, buckets.sumOf { it.listenedMs })
        assertEquals(365, buckets.sumOf { it.dayCount })
        val minCount = buckets.minOf { it.dayCount }
        val maxCount = buckets.maxOf { it.dayCount }
        assertTrue("Expected balanced buckets, got min=$minCount max=$maxCount", maxCount - minCount <= 1)
        assertEquals(days.first().dayKey, buckets.first().startDayKey)
        assertEquals(days.last().dayKey, buckets.last().endDayKey)
    }

    @Test
    fun formatDayLabel_formatsIsoDatesAndLeavesFallback() {
        assertEquals("05.01", StatsDisplay.formatDayLabel("2027-01-05"))
        assertEquals("31.12", StatsDisplay.formatDayLabel("2026-12-31"))
        assertEquals("custom", StatsDisplay.formatDayLabel("custom"))
    }

    private fun sampleDays(count: Int): List<DailyTotal> =
        (1..count).map { day ->
            DailyTotal(
                dayKey = "2026-12-%02d".format(day),
                listenedMs = day * 10_000L
            )
        }
}
