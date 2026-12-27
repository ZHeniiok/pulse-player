package com.pulse.player.recognition

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** A public post can identify a song even if the recognition service cannot open TikTok. */
internal class TikTokPage(
    val link: TikTokLink,
    val hint: Recognition.Match? = null,
    val sound: HttpUrl? = null
)

internal class TikTokResolver(client: OkHttpClient = OkHttpClient()) {
    private val http = client.newBuilder()
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .callTimeout(9, TimeUnit.SECONDS)
        .build()

    suspend fun resolve(link: TikTokLink): TikTokPage = withContext(Dispatchers.IO) {
        var current = link
        val visited = mutableSetOf<HttpUrl>()
        withTimeoutOrNull(15_000) {
            repeat(4) {
                if (!visited.add(current.url)) return@withTimeoutOrNull null
                val page = readPage(current.url) ?: return@withTimeoutOrNull null
                currentCoroutineContext().ensureActive()
                if (page.redirect == null) {
                    return@withTimeoutOrNull parseTikTokPage(current, page.html)
                }
                val next = current.url.resolve(page.redirect) ?: return@withTimeoutOrNull null
                // Validate every hop. Never follow the page's links to other sites.
                current = TikTokLink.fromUrl(next) ?: return@withTimeoutOrNull null
            }
            null
        } ?: TikTokPage(current)
    }

    private class Page(val redirect: String? = null, val html: String = "")

    private suspend fun readPage(url: HttpUrl): Page? = suspendCancellableCoroutine { cont ->
        val request = Request.Builder().url(url)
            .header("Accept", "text/html")
            .header("User-Agent", "PulseLink/1.2.2 (Android; +https://github.com/ZHeniiok/pulse-player)")
            .build()
        val call = http.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = cont.resume(null)

            override fun onResponse(call: Call, response: Response) {
                val page = try {
                    response.use {
                        when {
                            it.isRedirect -> it.header("Location")?.let { target -> Page(redirect = target) }
                            !it.isSuccessful || it.body?.contentType()?.subtype != "html" -> null
                            else -> Page(html = it.peekBody(2L * 1024 * 1024).string())
                        }
                    }
                } catch (_: IOException) {
                    null
                }
                cont.resume(page)
            }
        })
    }
}

private val scriptTag = Regex("""<script\b[^>]*\bid\s*=\s*["'](api-data|__UNIVERSAL_DATA_FOR_REHYDRATION__)["'][^>]*>""", RegexOption.IGNORE_CASE)
private val postId = Regex("""/(?:video|photo)/(\d+)(?:/|$)""")
private fun JsonObject.field(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

internal fun parseTikTokPage(link: TikTokLink, html: String): TikTokPage {
    val empty = TikTokPage(link)
    val item = scriptTag.findAll(html).firstNotNullOfOrNull { tag ->
        val start = tag.range.last + 1
        val end = html.indexOf("</script>", start, ignoreCase = true)
        if (end <= start) return@firstNotNullOfOrNull null
        val root = try {
            Json.parseToJsonElement(html.substring(start, end)) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        } ?: return@firstNotNullOfOrNull null
        // Mobile HTML carries a separate api-data block alongside the app settings.
        val detail = if (tag.groupValues[1] == "api-data") {
            root["videoDetail"]
        } else {
            (root["__DEFAULT_SCOPE__"] as? JsonObject)?.get("webapp.video-detail")
        }
        val info = (detail as? JsonObject)?.get("itemInfo") as? JsonObject
        info?.get("itemStruct") as? JsonObject
    } ?: return empty
    val id = postId.find(link.url.encodedPath)?.groupValues?.get(1)
    if (id != null && id != item.field("id")) return empty
    if (item.field("privateItem") == "true") return empty

    val music = item["music"] as? JsonObject
    if (music?.field("private") == "true") return empty
    val hint = music?.trackCredit() ?: captionCredit(item.field("desc"))
    val sound = music?.field("playUrl")?.toHttpUrlOrNull()?.takeIf { url ->
        url.isHttps && url.port == 443 && url.username.isEmpty() && url.password.isEmpty() &&
            listOf("tiktokcdn.com", "tiktokcdn-us.com", "tiktok.com", "muscdn.com").any {
                url.host == it || url.host.endsWith(".$it")
            }
    }
    return TikTokPage(link, hint, sound)
}

private val genericTitles = listOf(
    "original sound", "original audio", "оригинальный звук", "оригінальний звук",
    "son original", "sonido original", "som original", "originalton", "suono originale"
)

private fun JsonObject.trackCredit(): Recognition.Match? {
    val title = field("title")
    val artist = field("authorName")
    if (field("original") == "true" || title.isBlank() || artist.isBlank() ||
        genericTitles.any { title.startsWith(it, ignoreCase = true) }) return null
    return Recognition.Match(title, artist, Recognition.Source.TIKTOK)
}

// Only use explicit credits. A generic caption, hashtag or uploader name is not a track.
private val creditPatterns = listOf(
    Regex("""[«“"]([^»”"\n]{1,100})[»”"]\s*[-–—]\s*(?:песня|пісня|трек|композиция|композиція)\s+(?:[\p{L}-]+\s+){0,3}?(?:исполнителя|исполнительницы|группы|артиста|виконавця|виконавиці|гурту)\s+([^,;(\n#]{1,80})""", RegexOption.IGNORE_CASE),
    Regex("""[“"]([^”"\n]{1,100})[”"]\s+(?:is (?:a )?song )?by\s+([^,;(\n#]{1,80})""", RegexOption.IGNORE_CASE)
)
private val artistFirst = Regex("""(?:^|\n)\s*(?:🎵|🎶|♬|(?:music|song|track|трек|музыка|музика|песня|пісня)\s*[:：])\s*([^\n#]{1,80}?)\s+[-–—]\s+([^\n#]{1,100})""", RegexOption.IGNORE_CASE)

internal fun captionCredit(description: String): Recognition.Match? {
    val text = description.take(1500)
    val direct = creditPatterns.firstNotNullOfOrNull { it.find(text) }
    val parts = (direct ?: artistFirst.find(text))?.groupValues ?: return null
    val title = parts[if (direct == null) 2 else 1].trim()
    val artist = parts[if (direct == null) 1 else 2].trim()
    if (artist.isEmpty() || title.isEmpty() || "://" in artist || "://" in title) return null
    return Recognition.Match(title, artist, Recognition.Source.CAPTION)
}
