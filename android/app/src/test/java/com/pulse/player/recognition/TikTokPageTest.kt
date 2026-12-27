package com.pulse.player.recognition

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class TikTokPageTest {
    private val link = requireNotNull(TikTokLink.fromText("https://www.tiktok.com/@owner/video/345"))
    private val short = requireNotNull(TikTokLink.fromText("https://vt.tiktok.com/Test123/"))
    private fun html(
        title: String = "оригинальный звук",
        original: Boolean = true,
        sound: String = "https://v16m.tiktokcdn.com/demo",
        caption: String = "«Пример» — песня российского исполнителя Группа (Имя), выпущенная в 2020 году."
    ) = """<script type="application/json" id="__UNIVERSAL_DATA_FOR_REHYDRATION__">
        {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"itemInfo":{"itemStruct":{
        "id":"345","desc":"$caption","music":{"title":"$title","original":$original,
        "authorName":"Artist","playUrl":"$sound"}}}}}}
        </script>"""

    @Test fun usesExplicitCaptionForOriginalSoundsOnlyAsAHint() {
        val page = parseTikTokPage(link, html())
        val hint = Recognition.Match("Пример", "Группа", Recognition.Source.CAPTION)
        assertEquals(hint, page.hint)
        assertEquals(hint, linkResult(Recognition.InvalidFile, page.hint))
        assertEquals(hint, linkResult(Recognition.NoMatch, page.hint))
        val audio = Recognition.Match("Audio", "Musician")
        assertEquals(audio, linkResult(audio, page.hint))
    }

    @Test fun prioritizesMusicCreditOverCaptionAndRejectsPlaceholders() {
        assertEquals(Recognition.Match("Example", "Artist", Recognition.Source.TIKTOK),
            parseTikTokPage(link, html("Example", false)).hint)
        assertNull(parseTikTokPage(link, html("Original sound - uploader", false, caption = "#music")).hint)
        assertNull(parseTikTokPage(link, html(caption = "My holidays - 2025")).hint)
        assertEquals(Recognition.Match("Title", "Artist", Recognition.Source.CAPTION),
            captionCredit("Music: Artist — Title #track"))
        assertEquals("Гурт", captionCredit("«Назва» — пісня гурту Гурт, 2024")?.artist)
    }

    @Test fun handlesMobilePageWithSeparateSettingsAndVideoData() {
        val html = """<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__">{"__DEFAULT_SCOPE__":{}}</script>
            <script id="api-data">
            {"videoDetail":{"itemInfo":{"itemStruct":{"id":"345","desc":"Music: Singer — Example"}}}}
            </script>"""
        assertEquals(Recognition.Match("Example", "Singer", Recognition.Source.CAPTION),
            parseTikTokPage(link, html).hint)
    }

    @Test fun validatesPostIdentityVisibilityAndData() {
        for (body in listOf("<html></html>", html().replace("345", "123"), html().replace(
            "\"original\":true", "\"private\":true"), html().replace("itemInfo", "missing"),
            html().replace("345", "unterminated\""))) {
            val page = parseTikTokPage(link, body)
            assertNull(page.hint)
            assertNull(page.sound)
        }
    }

    @Test fun sendsOnlyValidatedSoundReferenceToAudD() {
        val page = parseTikTokPage(link, html(sound = "https://v16m.tiktokcdn.com/demo?a=1&b=2"))
        val buf = Buffer()
        AudD().request(page, "").body!!.writeTo(buf)
        val data = buf.readUtf8()
        assertTrue(data.contains("https://v16m.tiktokcdn.com/demo?a=1&b=2"))
        assertFalse(data.contains("Пример"))
        assertFalse(data.contains("@owner"))
        for (bad in listOf("http://a.tiktokcdn.com/x", "https://tiktokcdn.com.example.org/x",
            "https://user@cdn.tiktok.com/x", "https://a.tiktok.com:444/x", "file:///tmp/test")) {
            assertNull(parseTikTokPage(link, html(sound = bad)).sound)
        }
    }

    private fun redirect(target: String, seen: MutableList<String>) = TikTokResolver(
        OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            seen.add(req.url.toString())
            val res = Response.Builder().request(req).protocol(Protocol.HTTP_1_1).message("ok")
            if (seen.size == 1) res.code(301).header("Location", target) else res.code(200)
            res.body(html().toResponseBody("text/html".toMediaType())).build()
        }.build()
    )

    @Test fun expandsShortLinkBeforeReadingMusicAndStripsTracking() = runBlocking {
        val seen = mutableListOf<String>()
        val page = redirect(link.url.toString() + "?_t=secret", seen).resolve(short)
        assertEquals(listOf(short.url.toString(), link.url.toString()), seen)
        assertEquals("Пример", page.hint?.title)
    }

    @Test fun neverFollowsExternalOrLoopingRedirects() = runBlocking {
        for (target in listOf("https://example.org/other", short.url.toString())) {
            val seen = mutableListOf<String>()
            val page = redirect(target, seen).resolve(short)
            assertEquals(listOf(short.url.toString()), seen)
            assertNull(page.hint)
        }
    }
}
