package com.pulse.player.recognition

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Only send the public page URL, without the share caption, tracking query or fragment. */
internal class TikTokLink private constructor(val url: HttpUrl) {
    companion object {
        private val links = Regex("""https?://[^\s<>"“”«»]+""", RegexOption.IGNORE_CASE)
        private val hosts = setOf(
            "tiktok.com", "www.tiktok.com", "m.tiktok.com", "vm.tiktok.com",
            "vt.tiktok.com", "lite.tiktok.com"
        )

        fun fromText(text: String): TikTokLink? =
            links.findAll(text).firstNotNullOfOrNull { match ->
                val raw = match.value.trimEnd('.', ',', ':', ';', '!', ')', ']', '}', '\'', '…', '。')
                val url = raw.toHttpUrlOrNull() ?: return@firstNotNullOfOrNull null
                if (url.host !in hosts || url.username.isNotEmpty() || url.password.isNotEmpty() ||
                    url.port != HttpUrl.defaultPort(url.scheme)
                ) return@firstNotNullOfOrNull null
                TikTokLink(
                    url.newBuilder().scheme("https").port(443)
                        .query(null).fragment(null).build()
                )
            }
    }
}
