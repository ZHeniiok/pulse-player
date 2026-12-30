package com.pulse.player.recognition

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class TikTokSessionTest {
    private val page = "https://www.tiktok.com/@example/video/123".toHttpUrl()
    private val media = "https://v16-webapp-prime.tiktok.com/video/example".toHttpUrl()
    private val base = OkHttpClient()

    @Test fun onePostSharesItsAnonymousSessionWithItsVideoOnly() {
        val session = newTikTokSession(base)
        val jar = session.cookieJar
        jar.saveFromResponse(page, listOf(
            requireNotNull(Cookie.parse(page, "demo=one; Domain=.tiktok.com; Path=/; Secure")),
            requireNotNull(Cookie.parse(page, "local=two; Path=/; Secure")),
            requireNotNull(Cookie.parse(page, "scoped=three; Path=/different; Domain=.tiktok.com"))
        ))
        val videoClient = session.newBuilder().followRedirects(false).build()
        assertEquals(listOf("demo"), videoClient.cookieJar.loadForRequest(media).map { it.name })
        for (blocked in listOf("https://api.audd.io/", "https://www.tiktok.com.example.org/",
            "http://www.tiktok.com/", "https://cdn.tiktokcdn.com/")) {
            assertTrue(jar.loadForRequest(blocked.toHttpUrl()).isEmpty())
        }
        assertTrue(newTikTokSession(base).cookieJar.loadForRequest(media).isEmpty())
        assertTrue(base.cookieJar.loadForRequest(media).isEmpty())
    }

    @Test fun updatedAndExpiredSessionCookiesAreRespected() {
        val jar = newTikTokSession(base).cookieJar
        for (value in listOf("old", "fresh", "deleted; Max-Age=0")) {
            val cookie = Cookie.parse(page, "demo=$value; Domain=.tiktok.com; Path=/; Secure")
            jar.saveFromResponse(page, listOf(requireNotNull(cookie)))
            if (value == "fresh") assertEquals("fresh", jar.loadForRequest(media).single().value)
        }
        assertTrue(jar.loadForRequest(media).isEmpty())
    }

    @Test fun refreshUsesCanonicalPostAndOnlyRetriesChangedDownloads() = kotlinx.coroutines.runBlocking {
        val short = requireNotNull(TikTokLink.fromText("https://vt.tiktok.com/YSJM2dQytN/"))
        val post = requireNotNull(TikTokLink.fromText("https://www.tiktok.com/@tilo4847/video/7713111438008585524"))
        val denied = Recognition.LinkFailure(LinkProblem.HTTP, 403)
        for (next in listOf(media, media.newBuilder().addQueryParameter("fresh","1").build())) {
            val requests = mutableListOf<TikTokLink>()
            val result = identifyPublicPost(short, {
                requests.add(it)
                TikTokPage(post, if (it == short) media else next)
            }) { if (it == media) denied else Recognition.NoMatch }
            assertEquals(listOf(short, post), requests)
            assertEquals(if (next == media) denied else Recognition.NoMatch, result)
        }
    }

    @Test fun auddAccessErrorDoesNotRefreshTheVideo() = kotlinx.coroutines.runBlocking {
        val link = requireNotNull(TikTokLink.fromUrl(page))
        var calls = 0
        assertEquals(Recognition.AccessDenied, identifyPublicPost(link, {
            calls++
            TikTokPage(link, media)
        }) { Recognition.AccessDenied })
        assertEquals(1, calls)
    }
}
