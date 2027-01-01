package com.pulse.player.search

import com.pulse.player.data.Track
import com.pulse.player.data.TrackSource
import com.pulse.player.download.SearchResultItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchStage1Test {

    @Test
    fun historyCapsAt50NewestFirstAndRoundTrips() {
        var entries = emptyList<TikTokHistoryEntry>()
        for (i in 1..60) {
            entries = TikTokHistoryRules.append(
                existing = entries,
                title = "Track $i",
                artist = "Artist $i",
                recognizedAt = i.toLong(),
                id = "id-$i"
            )
        }
        assertEquals(50, entries.size)
        assertEquals("Track 60", entries.first().title)
        assertEquals("Track 11", entries.last().title)

        val decoded = TikTokHistoryRules.decode(TikTokHistoryRules.encode(entries))
        assertEquals(entries, decoded)
    }

    @Test
    fun historyFiltersByTitleOnlyCaseInsensitive() {
        val list = listOf(
            TikTokHistoryEntry("1", "Midnight City", "M83", 10L),
            TikTokHistoryEntry("2", "Starboy", "The Weeknd", 20L)
        )
        assertEquals(listOf(list[0]), TikTokHistoryRules.filterByTitle(list, "midnight"))
        assertTrue(TikTokHistoryRules.filterByTitle(list, "Weeknd").isEmpty())
        assertEquals(list, TikTokHistoryRules.filterByTitle(list, "  "))
    }

    @Test
    fun classifiesVariantsWithoutFalseMatches() {
        assertEquals(SearchResultVariant.ORIGINAL, classifySearchResultVariant("Midnight City"))
        assertEquals(SearchResultVariant.ORIGINAL, classifySearchResultVariant("Slow Dancing in the Dark"))
        assertEquals(SearchResultVariant.ORIGINAL, classifySearchResultVariant("Speed of Light"))
        assertEquals(SearchResultVariant.ORIGINAL, classifySearchResultVariant("Original Sin"))
        assertEquals(SearchResultVariant.ORIGINAL, classifySearchResultVariant("Track (Original Mix)"))
        assertEquals(SearchResultVariant.ORIGINAL, classifySearchResultVariant("Track (Radio Edit)"))
        assertEquals(SearchResultVariant.ORIGINAL, classifySearchResultVariant("Track (Non-Remix)"))
        assertEquals(SearchResultVariant.ORIGINAL, classifySearchResultVariant("Track (Unremixed)"))
        assertEquals(SearchResultVariant.ORIGINAL, classifySearchResultVariant("Slowly"))

        assertEquals(SearchResultVariant.REMIX, classifySearchResultVariant("Track (Artist Remix)"))
        assertEquals(SearchResultVariant.REMIX, classifySearchResultVariant("Track [RMX]"))
        assertEquals(SearchResultVariant.REMIX, classifySearchResultVariant("Track - Rework"))

        assertEquals(SearchResultVariant.SLOWED, classifySearchResultVariant("Track (Slowed + Reverb)"))
        assertEquals(SearchResultVariant.SLOWED, classifySearchResultVariant("Track (Slowed)"))
        assertEquals(SearchResultVariant.SLOWED, classifySearchResultVariant("Track (Ultra Slowed)"))

        assertEquals(SearchResultVariant.SPED_UP, classifySearchResultVariant("Track (Sped Up)"))
        assertEquals(SearchResultVariant.SPED_UP, classifySearchResultVariant("Track - Speed Up"))
        assertEquals(SearchResultVariant.SPED_UP, classifySearchResultVariant("Track (Nightcore)"))
    }

    @Test
    fun previewMatcherRequiresExactUrlOrExactTitleAndArtist() {
        val localUrlTrack = Track(
            id = "t1",
            title = "Different Title",
            artist = "Different Artist",
            source = TrackSource.YOUTUBE_MUSIC,
            audioPath = "/music/t1.m4a",
            originalUrl = "https://www.youtube.com/watch?v=abc123/"
        )
        val localMetaTrack = Track(
            id = "t2",
            title = "Blinding Lights",
            artist = "The Weeknd",
            source = TrackSource.LOCAL,
            audioPath = "/music/t2.m4a",
            originalUrl = ""
        )
        val trashedTrack = Track(
            id = "t3",
            title = "Deleted Song",
            artist = "Artist",
            source = TrackSource.LOCAL,
            audioPath = "/music/t3.m4a",
            originalUrl = "https://www.youtube.com/watch?v=del",
            deletedAt = 1234L
        )
        val tracks = listOf(localUrlTrack, localMetaTrack, trashedTrack)

        val urlMatch = SearchResultItem("r1", "Any", "Any", 1000, null, "HTTPS://WWW.YOUTUBE.COM/watch?v=abc123")
        assertEquals(localUrlTrack, matchLocalTrackForPreview(urlMatch, tracks))

        val metaMatch = SearchResultItem("r2", " blinding lights ", "THE WEEKND", 1000, null, "")
        assertEquals(localMetaTrack, matchLocalTrackForPreview(metaMatch, tracks))

        val partialMatch = SearchResultItem("r3", "Blinding", "The Weeknd", 1000, null, "")
        assertNull(matchLocalTrackForPreview(partialMatch, tracks))

        val blankUrlNoMatch = SearchResultItem("r4", "Other", "Other", 1000, null, "")
        assertNull(matchLocalTrackForPreview(blankUrlNoMatch, tracks))

        val trashedNoMatch = SearchResultItem("r5", "Deleted Song", "Artist", 1000, null, "https://www.youtube.com/watch?v=del")
        assertNull(matchLocalTrackForPreview(trashedNoMatch, tracks))

        assertNotNull(matchLocalTrackForPreview(urlMatch, tracks))
    }

    @Test
    fun previewResumeTrackerOnlyResumesWhenAppropriate() {
        val tracker = PreviewResumeTracker()

        tracker.onStart(isSwitchingPreview = false, mainWasPlaying = true)
        tracker.onStart(isSwitchingPreview = true, mainWasPlaying = false)
        assertTrue(tracker.onStop(PreviewStopReason.USER_STOP))

        tracker.onStart(isSwitchingPreview = false, mainWasPlaying = true)
        assertTrue(tracker.onStop(PreviewStopReason.ENDED))

        tracker.onStart(isSwitchingPreview = false, mainWasPlaying = false)
        assertFalse(tracker.onStop(PreviewStopReason.ENDED))

        tracker.onStart(isSwitchingPreview = false, mainWasPlaying = true)
        assertFalse(tracker.onStop(PreviewStopReason.AUDIO_FOCUS_LOSS))

        tracker.onStart(isSwitchingPreview = false, mainWasPlaying = true)
        assertFalse(tracker.onStop(PreviewStopReason.LIFECYCLE_STOP))

        tracker.onStart(isSwitchingPreview = false, mainWasPlaying = true)
        assertFalse(tracker.onStop(PreviewStopReason.MAIN_TAKEOVER))

        tracker.onStart(isSwitchingPreview = false, mainWasPlaying = true)
        assertFalse(tracker.onStop(PreviewStopReason.ERROR))
    }
}
