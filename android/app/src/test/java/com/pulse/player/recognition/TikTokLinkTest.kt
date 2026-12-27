package com.pulse.player.recognition

import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TikTokLinkTest {
    private fun link(text: String) = TikTokLink.fromText(text)?.url?.toString()

    @Test fun extractsPageWithoutCaptionOrTracking() {
        val page = "https://www.tiktok.com/@name.1/video/1234567890123456789"
        assertEquals(page, link("Смотри! $page?_t=secret&_r=1#section\nTikTok"))
        assertEquals(page, link("«$page»"))
        assertEquals(page, link("($page)."))
    }

    @Test fun handlesShortLinksAndSlideshows() {
        for (url in listOf("https://vm.tiktok.com/Z1234/", "https://vt.tiktok.com/Z1234/",
            "https://www.tiktok.com/t/Z1234/", "https://www.tiktok.com/@a/photo/12345")) {
            assertEquals(url, link("Смотри $url?share_id=1"))
        }
        assertEquals("https://vm.tiktok.com/Z1234/", link("HTTP://VM.TIKTOK.COM/Z1234/"))
    }

    @Test fun doesNotInterceptUnrelatedSharesOrCredentials() {
        for (text in listOf("https://tiktok.com.example.org/video/123", "https://nottiktok.com/abc",
            "https://www.tiktok.com@other.example/video/123", "https://user@www.tiktok.com/video/123",
            "https://example.org/?redirect=https://vm.tiktok.com/abc", "https://tiktok.com:81/a",
            "https://open.spotify.com/track/abc", "https://music.youtube.com/watch?v=x", "TikTok remix")) {
            assertNull(text, link(text))
        }
    }

    @Test fun postsOnlyTheUrlAndTokenForSharedLinks() {
        val link = requireNotNull(TikTokLink.fromText("private caption https://vt.tiktok.com/AbC/?id=secret"))
        val request = AudD().request(TikTokPage(link), "")
        val buffer = Buffer()
        request.body!!.writeTo(buffer)
        val form = buffer.readUtf8()
        assertEquals("https://api.audd.io/", request.url.toString())
        assertEquals("POST", request.method)
        assertTrue(form.contains("name=\"url\""))
        assertTrue(form.contains("\r\n\r\nhttps://vt.tiktok.com/AbC/\r\n"))
        assertTrue(form.contains("\r\n\r\ntest\r\n"))
        assertFalse(form.contains("name=\"file\""))
        assertFalse(form.contains("secret"))
        assertFalse(form.contains("private caption"))
    }

    @Test fun offersFileFallbackForInaccessiblePagesAndUnmatchedSongs() {
        val badUrl = parseResponse(200, """{"status":"error","error":{"error_code":600}}""")
        assertEquals(Recognition.LinkFailure(false), linkResult(badUrl))
        assertEquals(Recognition.LinkFailure(true), linkResult(Recognition.NoMatch))
        assertEquals(Recognition.TokenError, linkResult(Recognition.TokenError))
        val song = Recognition.Match("Title", "Artist")
        assertEquals(song.copy(tentative = true), linkResult(song))
    }
}
