package com.pulse.player.search

import com.pulse.player.download.SearchResultItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubePreviewUrlTest {
    @Test
    fun buildEmbedHtmlUsesFixedViewportIframeWithoutPercentHeight() {
        val html = YouTubePreviewUrl.buildEmbedHtml("dQw4w9WgXcQ")
        assertNotNull(html)
        val body = html!!

        assertTrue(body.contains("position: fixed;"))
        assertTrue(body.contains("inset: 0;"))
        assertTrue(body.contains("width: 100vw;"))
        assertTrue(body.contains("height: 100vh;"))
        assertTrue(body.contains("min-height: 200px;"))
        assertFalse(body.contains("height: 100%;"))
        assertTrue(body.contains("https://www.youtube.com/embed/dQw4w9WgXcQ?playsinline=1&autoplay=0&end=30&rel=0"))
        assertTrue(body.contains("""referrerpolicy="strict-origin-when-cross-origin""""))
    }

    @Test
    fun buildEmbedHtmlRejectsInvalidVideoId() {
        assertNull(YouTubePreviewUrl.buildEmbedHtml("bad"))
    }

    @Test
    fun extractVideoIdFromUrlSupportsStandardWatchUrlsWithQuery() {
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubePreviewUrl.extractVideoIdFromUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubePreviewUrl.extractVideoIdFromUrl(
                "https://www.youtube.com/watch?list=PL123456&v=dQw4w9WgXcQ&t=42s"
            )
        )
        assertEquals(
            "AbC-_123456",
            YouTubePreviewUrl.extractVideoIdFromUrl(
                "http://music.youtube.com/watch?v=AbC-_123456&feature=share"
            )
        )
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubePreviewUrl.extractVideoIdFromUrl(
                "https://m.youtube.com/watch?v=dQw4w9WgXcQ&si=abc"
            )
        )
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubePreviewUrl.extractVideoIdFromUrl("  https://youtube.com/watch?v=dQw4w9WgXcQ  ")
        )
    }

    @Test
    fun extractVideoIdFromUrlSupportsShortLinks() {
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubePreviewUrl.extractVideoIdFromUrl("https://youtu.be/dQw4w9WgXcQ")
        )
        assertEquals(
            "AbC-_123456",
            YouTubePreviewUrl.extractVideoIdFromUrl("https://www.youtu.be/AbC-_123456?t=15")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubePreviewUrl.extractVideoIdFromUrl("https://youtu.be/dQw4w9WgXcQ/extra")
        )
    }

    @Test
    fun extractVideoIdFromUrlSupportsShortsEmbedAndLive() {
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubePreviewUrl.extractVideoIdFromUrl(
                "https://www.youtube.com/shorts/dQw4w9WgXcQ?feature=share"
            )
        )
        assertEquals(
            "AbC-_123456",
            YouTubePreviewUrl.extractVideoIdFromUrl(
                "https://www.youtube.com/embed/AbC-_123456?start=10"
            )
        )
        assertEquals(
            "dQw4w9WgXcQ",
            YouTubePreviewUrl.extractVideoIdFromUrl(
                "https://www.youtube.com/live/dQw4w9WgXcQ?si=xyz"
            )
        )
    }

    @Test
    fun extractVideoIdFromUrlRejectsUnsafeSchemesHostsCredentialsAndInvalidIds() {
        val rejected = listOf(
            "",
            "   ",
            "not a url",
            "javascript:alert(1)",
            "ftp://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "file:///etc/passwd",
            "data:text/html,<script>alert(1)</script>",
            "https://evil.com/watch?v=dQw4w9WgXcQ",
            "https://youtube.com.evil.com/watch?v=dQw4w9WgXcQ",
            "https://notyoutube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be.evil.com/dQw4w9WgXcQ",
            "https://user:pass@www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://user@youtu.be/dQw4w9WgXcQ",
            "https://www.youtube.com/watch?v=short",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ1",
            "https://www.youtube.com/watch?v=dQw4w9WgXc!",
            "https://www.youtube.com/watch?v=dQw4w9WgXc%21",
            "https://www.youtube.com/watch",
            "https://www.youtube.com/watch?list=PL123456",
            "https://www.youtube.com/channel/dQw4w9WgXcQ",
            "https://youtu.be/",
            "https://www.youtube.com/shorts/short",
            "https://www.youtube.com/embed/dQw4w9WgXcQ1",
            "https://www.youtube.com/live/bad!"
        )
        for (url in rejected) {
            assertNull("Expected null for URL: $url", YouTubePreviewUrl.extractVideoIdFromUrl(url))
        }
    }

    @Test
    fun resolveVideoIdFallsBackToItemIdAndRejectsInvalidItem() {
        val urlPreferred = SearchResultItem(
            id = "AbC-_123456",
            title = "Track",
            artist = "Artist",
            durationMs = 180_000L,
            artworkUrl = null,
            url = "https://youtu.be/dQw4w9WgXcQ"
        )
        assertEquals("dQw4w9WgXcQ", YouTubePreviewUrl.resolveVideoId(urlPreferred))

        val idFallback = SearchResultItem(
            id = "AbC-_123456",
            title = "Track",
            artist = "Artist",
            durationMs = 180_000L,
            artworkUrl = null,
            url = "https://evil.com/watch?v=dQw4w9WgXcQ"
        )
        assertEquals("AbC-_123456", YouTubePreviewUrl.resolveVideoId(idFallback))

        val blankUrlFallback = idFallback.copy(url = "")
        assertEquals("AbC-_123456", YouTubePreviewUrl.resolveVideoId(blankUrlFallback))

        val invalidItem = SearchResultItem(
            id = "invalid-id",
            title = "Track",
            artist = "Artist",
            durationMs = 180_000L,
            artworkUrl = null,
            url = "javascript:alert(1)"
        )
        assertNull(YouTubePreviewUrl.resolveVideoId(invalidItem))
    }

    @Test
    fun buildEmbedUrlReturnsCanonicalUrlAndRejectsInjection() {
        val item = SearchResultItem(
            id = "ignored",
            title = "Track",
            artist = "Artist",
            durationMs = 180_000L,
            artworkUrl = null,
            url = "https://m.youtube.com/watch?v=dQw4w9WgXcQ&autoplay=1&end=999"
        )
        assertEquals(
            "https://www.youtube.com/embed/dQw4w9WgXcQ?playsinline=1&autoplay=0&end=30&rel=0",
            YouTubePreviewUrl.buildEmbedUrl(item)
        )
        assertEquals(
            "https://www.youtube.com/embed/AbC-_123456?playsinline=1&autoplay=0&end=30&rel=0",
            YouTubePreviewUrl.buildEmbedUrlForVideoId("AbC-_123456")
        )

        val injectedIds = listOf(
            "dQw4w9WgXcQ\"><script>alert(1)</script>",
            "dQw4w9WgXcQ&autoplay=1",
            "dQw4w9WgXcQ?autoplay=1",
            "../dQw4w9WgXcQ"
        )
        for (badId in injectedIds) {
            assertNull(YouTubePreviewUrl.buildEmbedUrlForVideoId(badId))
            assertNull(YouTubePreviewUrl.buildEmbedHtml(badId))
            assertNull(YouTubePreviewUrl.buildEmbedUrl(item.copy(id = badId, url = "")))
        }
        assertNull(
            YouTubePreviewUrl.buildEmbedUrl(
                item.copy(
                    id = "invalid",
                    url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ%22%3E%3Cscript%3E"
                )
            )
        )
    }
}
