package com.pulse.player.recognition

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.HttpUrl.Companion.toHttpUrl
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
        "authorName":"Artist","playUrl":"https://v16m.tiktokcdn.com/unrelated"},"video":{"downloadAddr":"$sound"}}}}}}
        </script>"""

    @Test fun ignoresCaptionsAndTrackCreditsEvenWhenTheyLookLikeSongs() {
        val body = html("Wrong song", false, caption = "Music: Wrong — Name")
        val page = parseTikTokPage(link, body)
        assertEquals("https://v16m.tiktokcdn.com/demo", page.video.toString())
        assertNull(parseTikTokPage(link, body.replace("downloadAddr", "playAddr")).video)
        assertEquals(parseTikTokPage(link, html()).video, page.video)
        assertEquals(Recognition.LinkFailure(LinkProblem.NO_MATCH), linkResult(Recognition.NoMatch))
    }

    @Test fun handlesMobilePageWithSeparateSettingsAndVideoData() {
        val html = """<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__">{"__DEFAULT_SCOPE__":{}}</script>
            <script id="api-data">
            {"videoDetail":{"itemInfo":{"itemStruct":{"id":"345","desc":"Music: Singer — Example"}}}}
            </script>"""
        assertNull(parseTikTokPage(link, html).video)
    }

    @Test fun validatesPostIdentityVisibilityAndData() {
        for (body in listOf("<html></html>", html().replace("345", "123"), html().replace(
            "\"original\":true", "\"private\":true"), html().replace("itemInfo", "missing"),
            html().replace("345", "unterminated\""))) {
            val page = parseTikTokPage(link, body)
            assertNull(page.video)
        }
    }

    @Test fun respectsDownloadRestrictionsAndRejectsOffSiteMedia() {
        val page = parseTikTokPage(link, html(sound = "https://v16m.tiktokcdn.com/demo?a=1&b=2"))
        assertEquals("a=1&b=2", page.video?.query)
        assertNull(parseTikTokPage(link, html().replace("\"video\":", "\"itemControl\":{\"canDownload\":false},\"video\":")).video)
        assertNull(parseTikTokPage(short, html()).video)
        for (bad in listOf("http://a.tiktokcdn.com/x", "https://tiktokcdn.com.example.org/x",
            "https://user@cdn.tiktok.com/x", "https://a.tiktok.com:444/x", "file:///tmp/test")) {
            assertNull(parseTikTokPage(link, html(sound = bad)).video)
        }
    }

    @Test fun temporaryVideoIsDeletedOnSuccessFailureAndCancellation() = runBlocking {
        val cache = kotlin.io.path.createTempDirectory().toFile()
        val url = "https://v16m.tiktokcdn.com/demo".toHttpUrl()
        val downloader = TikTokVideo(OkHttpClient.Builder().addInterceptor {
            Response.Builder().request(it.request()).protocol(Protocol.HTTP_1_1).message("ok").code(200)
                .body("0000ftypisom".toResponseBody("video/mp4".toMediaType())).build()
        }.build())
        try {
            assertEquals(Recognition.NoMatch, downloader.withVideo(url, cache) {
                assertEquals("0000ftypisom", it.readText())
                Recognition.NoMatch
            })
            assertTrue(cache.listFiles()!!.isEmpty())
            try {
                downloader.withVideo(url, cache) { throw kotlinx.coroutines.CancellationException() }
                fail()
            } catch (_: kotlinx.coroutines.CancellationException) { }
            assertTrue(cache.listFiles()!!.isEmpty())
        } finally { cache.deleteRecursively() }
        Unit
    }

    @Test fun htmlAndUntrustedRedirectsNeverReachExtractor() = runBlocking {
        val cache = kotlin.io.path.createTempDirectory().toFile()
        try {
            for (status in listOf(200, 302, 403)) {
                var calls = 0
                val downloader = TikTokVideo(OkHttpClient.Builder().addInterceptor {
                    calls++
                    Response.Builder().request(it.request()).protocol(Protocol.HTTP_1_1).message("x").code(status)
                        .header("Location", "https://other.example/clip")
                        .body("<html>error</html>".toResponseBody("text/html".toMediaType())).build()
                }.build())
                val result = downloader.withVideo("https://v16m.tiktokcdn.com/demo".toHttpUrl(), cache) {
                    error("Invalid response must not reach audio extraction")
                }
                val expected = if (status == 403) Recognition.LinkFailure(LinkProblem.HTTP, 403)
                    else Recognition.LinkFailure(LinkProblem.DOWNLOAD)
                assertEquals(expected, result)
                assertEquals(1, calls)
                assertTrue(cache.listFiles()!!.isEmpty())
            }
        } finally { cache.deleteRecursively() }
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

    @Test fun expandsShortLinkBeforeReadingVideoAndStripsTracking() = runBlocking {
        val seen = mutableListOf<String>()
        val page = redirect(link.url.toString() + "?_t=secret", seen).resolve(short)
        assertEquals(listOf(short.url.toString(), link.url.toString()), seen)
        assertEquals("v16m.tiktokcdn.com", page.video?.host)
    }

    @Test fun neverFollowsExternalOrLoopingRedirects() = runBlocking {
        for (target in listOf("https://example.org/other", short.url.toString())) {
            val seen = mutableListOf<String>()
            val page = redirect(target, seen).resolve(short)
            assertEquals(listOf(short.url.toString()), seen)
            assertNull(page.video)
        }
    }
}
