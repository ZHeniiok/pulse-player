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
}
