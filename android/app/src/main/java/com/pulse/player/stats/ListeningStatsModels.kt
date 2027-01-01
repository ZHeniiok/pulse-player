package com.pulse.player.stats

enum class StatsRange(val days: Int) {
    LAST_7_DAYS(7),
    LAST_30_DAYS(30),
    LAST_365_DAYS(365)
}

data class TrackSnapshot(
    val id: String,
    val title: String,
    val artist: String
) {
    companion object {
        fun fromRaw(id: String?, title: CharSequence?, artist: CharSequence?): TrackSnapshot? {
            val normalizedId = id?.trim().orEmpty()
            if (normalizedId.isEmpty()) return null
            return TrackSnapshot(
                id = normalizedId,
                title = title?.toString()?.trim().orEmpty(),
                artist = artist?.toString()?.trim().orEmpty()
            )
        }
    }
}

data class DailyTrackStat(
    val dayKey: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val listenedMs: Long
)

data class TrackLibraryMeta(
    val id: String,
    val title: String,
    val artist: String
)

data class DailyTotal(
    val dayKey: String,
    val listenedMs: Long
)

data class TrackStatTotal(
    val trackId: String,
    val title: String,
    val artist: String,
    val listenedMs: Long
)

data class ArtistStatTotal(
    val artist: String,
    val listenedMs: Long
)

data class ListeningStatsSummary(
    val range: StatsRange,
    val startDayKey: String,
    val endDayKey: String,
    val totalListenedMs: Long,
    val dailyTotals: List<DailyTotal>,
    val topTracks: List<TrackStatTotal>,
    val topArtists: List<ArtistStatTotal>,
    val favoriteTotalListenedMs: Long,
    val favoriteTopTracks: List<TrackStatTotal>
)
