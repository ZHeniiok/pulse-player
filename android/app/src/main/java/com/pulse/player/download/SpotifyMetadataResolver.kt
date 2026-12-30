package com.pulse.player.download

import com.pulse.player.ui.i18n.*

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SpotifyTrackMeta(
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val durationMs: Long = 0L
)

class SpotifyMetadataResolver(private val context: android.content.Context) {

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    private val userAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    suspend fun resolve(rawUrl: String): SpotifyTrackMeta = withContext(Dispatchers.IO) {
        val finalUrl = resolveRedirects(rawUrl)
        val trackId = extractTrackId(finalUrl)

        // Strategy 1: Spotify Embed page __NEXT_DATA__ (gives exact artist + title + HD cover)
        if (trackId != null) {
            runCatching {
                fetchFromEmbed(trackId)
            }.getOrNull()?.let { return@withContext it }
        }

        // Strategy 2: Spotify public oEmbed endpoint
        runCatching {
            fetchFromOEmbed(finalUrl)
        }.getOrNull()?.let { return@withContext it }

        throw IllegalStateException(CopyText.Spotify.text(context.playerLanguage))
    }

    private fun resolveRedirects(url: String): String {
        if (url.contains("open.spotify.com/") && !url.contains("spotify.link")) {
            return url
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                resp.request.url.toString()
            }
        }.getOrDefault(url)
    }

    private fun extractTrackId(url: String): String? {
        val regex = Regex("""open\.spotify\.com/(?:intl-[a-zA-Z-]+/)?track/([a-zA-Z0-9]+)""")
        return regex.find(url)?.groupValues?.getOrNull(1)
    }

    private fun fetchFromEmbed(trackId: String): SpotifyTrackMeta? {
        val req = Request.Builder()
            .url("https://open.spotify.com/embed/track/$trackId")
            .header("User-Agent", userAgent)
            .build()
        val html = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }

        val nextDataRegex = Regex(
            """<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""",
            RegexOption.DOT_MATCHES_ALL
        )
        val jsonText = nextDataRegex.find(html)?.groupValues?.getOrNull(1) ?: return null
        val root = json.parseToJsonElement(jsonText).jsonObject
        val entity = root["props"]?.jsonObject
            ?.get("pageProps")?.jsonObject
            ?.get("state")?.jsonObject
            ?.get("data")?.jsonObject
            ?.get("entity")?.jsonObject ?: return null

        val title = entity["name"]?.jsonPrimitive?.content
            ?: entity["title"]?.jsonPrimitive?.content
            ?: return null

        val artists = entity["artists"]?.jsonArray
            ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }
            ?.joinToString(", ")
            ?.takeIf { it.isNotBlank() }
            ?: entity["subtitle"]?.jsonPrimitive?.content
            ?: CopyText.Artist.text(context.playerLanguage)

        val artworkUrl = entity["visualIdentity"]?.jsonObject
            ?.get("image")?.jsonArray
            ?.maxByOrNull { it.jsonObject["maxWidth"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0 }
            ?.jsonObject?.get("url")?.jsonPrimitive?.content
            ?: entity["coverArt"]?.jsonObject
                ?.get("sources")?.jsonArray
                ?.maxByOrNull { it.jsonObject["width"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0 }
                ?.jsonObject?.get("url")?.jsonPrimitive?.content

        val durationMs = entity["duration"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L

        return SpotifyTrackMeta(
            title = title,
            artist = artists,
            artworkUrl = artworkUrl,
            durationMs = durationMs
        )
    }

    private fun fetchFromOEmbed(url: String): SpotifyTrackMeta? {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val req = Request.Builder()
            .url("https://open.spotify.com/oembed?url=$encoded")
            .header("User-Agent", userAgent)
            .build()
        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string() ?: return null
        }
        val obj = json.parseToJsonElement(body).jsonObject
        val rawTitle = obj["title"]?.jsonPrimitive?.content ?: return null
        val thumb = obj["thumbnail_url"]?.jsonPrimitive?.content
        return SpotifyTrackMeta(
            title = rawTitle,
            artist = "Spotify",
            artworkUrl = thumb
        )
    }
}
