package com.pulse.player.recognition

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient

/** One anonymous web session per share. No TikTok app credentials or persistent cookies. */
internal fun newTikTokSession(client: OkHttpClient): OkHttpClient =
    client.newBuilder()
        .cookieJar(PostCookies())
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "PulseClip/1.2.6 (Android; +https://github.com/ZHeniiok/pulse-player)")
                .build()
            chain.proceed(request)
        }
        .build()

private class PostCookies : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, incoming: List<Cookie>) {
        if (!isTikTokMedia(url)) return
        val now = System.currentTimeMillis()
        for (cookie in incoming) {
            cookies.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
            if (cookie.expiresAt > now) cookies.add(cookie)
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isTikTokMedia(url)) return emptyList()
        val now = System.currentTimeMillis()
        return cookies.filter { it.expiresAt > now && it.matches(url) }.sortedByDescending { it.path.length }
    }
}
