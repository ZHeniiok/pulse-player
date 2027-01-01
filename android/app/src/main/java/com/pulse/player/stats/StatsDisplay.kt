package com.pulse.player.stats

data class StatsChartBucket(
    val startDayKey: String,
    val endDayKey: String,
    val listenedMs: Long,
    val dayCount: Int
)

/**
 * Pure formatting and chart-bucketing helpers for listening statistics UI.
 */
object StatsDisplay {

    /**
     * Formats [durationMs] including seconds using a compact, locale-independent format:
     * `M:SS` under one hour and `H:MM:SS` at or above one hour.
     */
    fun formatDurationWithSeconds(durationMs: Long): String {
        val totalSeconds = durationMs.coerceAtLeast(0L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    /**
     * Groups chronologically ordered [dailyTotals] into at most [maxBuckets] contiguous buckets
     * so charts stay readable on narrow screens (e.g. 360dp) without dropping any days.
     */
    fun groupDailyTotals(
        dailyTotals: List<DailyTotal>,
        maxBuckets: Int = 12
    ): List<StatsChartBucket> {
        if (dailyTotals.isEmpty() || maxBuckets <= 0) return emptyList()
        val size = dailyTotals.size
        if (size <= maxBuckets) {
            return dailyTotals.map { day ->
                StatsChartBucket(
                    startDayKey = day.dayKey,
                    endDayKey = day.dayKey,
                    listenedMs = day.listenedMs.coerceAtLeast(0L),
                    dayCount = 1
                )
            }
        }

        val bucketCount = minOf(maxBuckets, size)
        return List(bucketCount) { index ->
            val start = (index * size) / bucketCount
            val end = ((index + 1) * size) / bucketCount
            var sum = 0L
            for (i in start until end) {
                sum += dailyTotals[i].listenedMs.coerceAtLeast(0L)
            }
            StatsChartBucket(
                startDayKey = dailyTotals[start].dayKey,
                endDayKey = dailyTotals[end - 1].dayKey,
                listenedMs = sum,
                dayCount = end - start
            )
        }
    }

    /**
     * Formats an ISO day key (`YYYY-MM-DD`) as a short `DD.MM` axis label.
     */
    fun formatDayLabel(dayKey: String): String {
        val parts = dayKey.split('-')
        return if (parts.size == 3 && parts[1].length == 2 && parts[2].length == 2) {
            "${parts[2]}.${parts[1]}"
        } else {
            dayKey
        }
    }
}
