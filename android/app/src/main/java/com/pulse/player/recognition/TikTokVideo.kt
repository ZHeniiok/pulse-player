package com.pulse.player.recognition

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Fetch only a public download offered by the post, into private temporary storage. */
internal class TikTokVideo(client: OkHttpClient = OkHttpClient()) {
    private val http = client.newBuilder().followRedirects(false).retryOnConnectionFailure(false)
        .callTimeout(20, TimeUnit.SECONDS).build()

    suspend fun withVideo(
        url: HttpUrl, cache: File, process: suspend (File) -> Recognition
    ): Recognition {
        val failed = Recognition.LinkFailure(LinkProblem.DOWNLOAD)
        val large = Recognition.LinkFailure(LinkProblem.LARGE)
        if (!isTikTokMedia(url)) return failed
        val video = try { File.createTempFile("post-", ".mp4", cache) } catch (_: IOException) { return failed }
        try {
            var next = url
            repeat(3) {
                currentCoroutineContext().ensureActive()
                if (!isTikTokMedia(next)) return failed
                val req = Request.Builder().url(next).header("Referer", "https://www.tiktok.com/").build()
                val redirect = http.newCall(req).execute().use { response ->
                    if (response.isRedirect) {
                        return@use next.resolve(response.header("Location") ?: return failed) ?: return failed
                    }
                    val body = response.body ?: return failed
                    if (response.code != 200) return Recognition.LinkFailure(LinkProblem.HTTP, response.code)
                    if (body.contentLength() > MAX_BYTES) return large
                    val source = body.source()
                    if (!source.request(12) ||
                        source.peek().apply { skip(4) }.readUtf8(4) != "ftyp") return failed
                    video.outputStream().buffered().use { output ->
                        val block = ByteArray(32 * 1024)
                        var written = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = source.read(block)
                            if (n < 0) break
                            written += n
                            if (written > MAX_BYTES) return large
                            output.write(block, 0, n)
                        }
                    }
                    null
                }
                if (redirect == null) {
                    currentCoroutineContext().ensureActive()
                    return process(video)
                }
                next = redirect
            }
            return failed
        } catch (_: IOException) {
            return failed
        } finally {
            video.delete()
        }
    }

    private companion object { const val MAX_BYTES = 48L * 1024 * 1024 }
}

/** Refresh only the exact post, retaining its session. Never repeat an AudD request. */
internal suspend fun identifyPublicPost(
    link: TikTokLink,
    resolve: suspend (TikTokLink) -> TikTokPage,
    process: suspend (HttpUrl) -> Recognition
): Recognition {
    val page = resolve(link)
    val video = page.video ?: return Recognition.LinkFailure(LinkProblem.PAGE)
    val result = process(video)
    if (result != Recognition.LinkFailure(LinkProblem.HTTP, 403)) return result
    kotlinx.coroutines.delay(500)
    val fresh = resolve(page.link)
    val next = fresh.video ?: return result
    if (fresh.link.url != page.link.url || next == video) return result
    return process(next)
}
