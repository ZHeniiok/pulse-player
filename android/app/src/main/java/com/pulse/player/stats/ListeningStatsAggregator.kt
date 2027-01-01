package com.pulse.player.stats

import java.time.LocalDate

object ListeningStatsAggregator {

    fun aggregate(
        records: List<DailyTrackStat>,
        range: StatsRange,
        today: LocalDate,
        libraryMetaById: Map<String, TrackLibraryMeta> = emptyMap(),
        favoriteTrackIds: Set<String> = emptySet(),
        topLimit: Int = 50
    ): ListeningStatsSummary {
        val startDate = today.minusDays((range.days - 1).toLong())
        val startKey = startDate.toString()
        val endKey = today.toString()

        val dailyMap = LinkedHashMap<String, Long>(range.days)
        var dayCursor = startDate
        while (!dayCursor.isAfter(today)) {
            dailyMap[dayCursor.toString()] = 0L
            dayCursor = dayCursor.plusDays(1)
        }

        var totalMs = 0L
        val trackTotals = HashMap<String, Long>()
        val fallbackTitles = HashMap<String, String>()
        val fallbackArtists = HashMap<String, String>()

        for (record in records) {
            if (record.listenedMs <= 0L) continue
            if (record.dayKey < startKey || record.dayKey > endKey) continue

            totalMs += record.listenedMs
            dailyMap[record.dayKey] = (dailyMap[record.dayKey] ?: 0L) + record.listenedMs
            trackTotals[record.trackId] = (trackTotals[record.trackId] ?: 0L) + record.listenedMs

            val incomingTitle = record.title.trim()
            if (incomingTitle.isNotEmpty()) {
                fallbackTitles[record.trackId] = incomingTitle
            }
            val incomingArtist = record.artist.trim()
            if (incomingArtist.isNotEmpty()) {
                fallbackArtists[record.trackId] = incomingArtist
            }
        }

        val resolvedTracks = trackTotals.entries.map { (trackId, ms) ->
            val currentMeta = libraryMetaById[trackId]
            val title = currentMeta?.title?.trim()?.takeIf { it.isNotEmpty() }
                ?: fallbackTitles[trackId].orEmpty()
            val artist = currentMeta?.artist?.trim()?.takeIf { it.isNotEmpty() }
                ?: fallbackArtists[trackId].orEmpty()
            TrackStatTotal(
                trackId = trackId,
                title = title,
                artist = artist,
                listenedMs = ms
            )
        }

        val trackComparator = compareByDescending<TrackStatTotal> { it.listenedMs }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            .thenBy { it.trackId }

        val topTracks = resolvedTracks
            .sortedWith(trackComparator)
            .let { if (topLimit > 0) it.take(topLimit) else it }

        val artistTotals = HashMap<String, Long>()
        for (track in resolvedTracks) {
            val artistKey = track.artist.trim()
            if (artistKey.isEmpty()) continue
            artistTotals[artistKey] = (artistTotals[artistKey] ?: 0L) + track.listenedMs
        }

        val topArtists = artistTotals.entries
            .map { (artist, ms) -> ArtistStatTotal(artist = artist, listenedMs = ms) }
            .sortedWith(
                compareByDescending<ArtistStatTotal> { it.listenedMs }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.artist }
            )
            .let { if (topLimit > 0) it.take(topLimit) else it }

        val favoriteTracksAll = resolvedTracks.filter { it.trackId in favoriteTrackIds }
        val favoriteTotalMs = favoriteTracksAll.sumOf { it.listenedMs }
        val favoriteTopTracks = favoriteTracksAll
            .sortedWith(trackComparator)
            .let { if (topLimit > 0) it.take(topLimit) else it }

        return ListeningStatsSummary(
            range = range,
            startDayKey = startKey,
            endDayKey = endKey,
            totalListenedMs = totalMs,
            dailyTotals = dailyMap.entries.map { (dayKey, ms) -> DailyTotal(dayKey, ms) },
            topTracks = topTracks,
            topArtists = topArtists,
            favoriteTotalListenedMs = favoriteTotalMs,
            favoriteTopTracks = favoriteTopTracks
        )
    }
}
