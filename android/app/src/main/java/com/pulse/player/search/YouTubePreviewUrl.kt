package com.pulse.player.search

import com.pulse.player.download.SearchResultItem
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

internal object YouTubePreviewUrl {
    const val EMBED_REFERRER = "https://com.pulse.player.standalone/"
    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val ALLOWED_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "www.youtu.be"
    )

    fun extractVideoIdFromUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https" && scheme != "http") return null
        if (uri.userInfo != null) return null
        val host = uri.host?.lowercase() ?: return null
        if (host !in ALLOWED_HOSTS) return null

        val candidate = when (host) {
            "youtu.be", "www.youtu.be" -> {
                uri.path?.trim('/')?.substringBefore('/')?.takeIf { it.isNotEmpty() }
            }
            else -> {
                val path = uri.path.orEmpty()
                when {
                    path == "/watch" -> extractQueryParam(uri.rawQuery, "v")
                    path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore('/')
                    path.startsWith("/embed/") -> path.removePrefix("/embed/").substringBefore('/')
                    path.startsWith("/live/") -> path.removePrefix("/live/").substringBefore('/')
                    else -> null
                }
            }
        }
        return candidate?.takeIf { VIDEO_ID_REGEX.matches(it) }
    }

    fun resolveVideoId(item: SearchResultItem): String? {
        return extractVideoIdFromUrl(item.url)
            ?: item.id.takeIf { VIDEO_ID_REGEX.matches(it) }
    }

    fun buildEmbedUrl(item: SearchResultItem): String? {
        val videoId = resolveVideoId(item) ?: return null
        return buildEmbedUrlForVideoId(videoId)
    }

    fun buildEmbedUrlForVideoId(videoId: String): String? {
        if (!VIDEO_ID_REGEX.matches(videoId)) return null
        return "https://www.youtube.com/embed/$videoId?playsinline=1&autoplay=0&end=30&rel=0"
    }

    fun buildEmbedHtml(videoId: String): String? {
        val embedUrl = buildEmbedUrlForVideoId(videoId) ?: return null
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
              <style>
                html, body {
                  margin: 0;
                  padding: 0;
                  background: #000000;
                  overflow: hidden;
                }
                iframe {
                  position: fixed;
                  inset: 0;
                  border: 0;
                  width: 100vw;
                  height: 100vh;
                  min-height: 200px;
                  display: block;
                }
              </style>
            </head>
            <body>
              <iframe
                src="$embedUrl"
                title="YouTube preview"
                referrerpolicy="strict-origin-when-cross-origin"
                allow="fullscreen; encrypted-media; picture-in-picture"
                allowfullscreen>
              </iframe>
            </body>
            </html>
        """.trimIndent()
    }

    private fun extractQueryParam(rawQuery: String?, key: String): String? {
        if (rawQuery.isNullOrBlank()) return null
        for (pair in rawQuery.split('&')) {
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            if (pair.substring(0, idx) == key) {
                val rawValue = pair.substring(idx + 1)
                return runCatching {
                    URLDecoder.decode(rawValue, StandardCharsets.UTF_8.name())
                }.getOrNull()
            }
        }
        return null
    }
}
