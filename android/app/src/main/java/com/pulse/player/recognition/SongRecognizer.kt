package com.pulse.player.recognition

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class SongRecognizer(private val context: Context) {
    private val api = AudD()
    private val web = okhttp3.OkHttpClient()

    internal suspend fun identify(link: TikTokLink, token: String): Recognition =
        withContext(Dispatchers.IO) {
            val first = identifyPost(link, token)
            if (first == Recognition.LinkFailure(LinkProblem.HTTP, 403)) {
                kotlinx.coroutines.delay(500)
                identifyPost(link, token)
            } else first
        }

    private suspend fun identifyPost(link: TikTokLink, token: String): Recognition {
            val session = newTikTokSession(web)
            val page = TikTokResolver(session).resolve(link)
            val video = page.video ?: return Recognition.LinkFailure(LinkProblem.PAGE)
            return TikTokVideo(session).withVideo(video, context.cacheDir) { file ->
                linkResult(extractAndIdentify(Uri.fromFile(file), token))
            }
        }

    suspend fun identify(uri: Uri, token: String): Recognition {
        if (uri.scheme != "content" || uri.authority.isNullOrBlank()) return Recognition.InvalidFile
        return extractAndIdentify(uri, token)
    }

    private suspend fun extractAndIdentify(uri: Uri, token: String): Recognition =
        withContext(Dispatchers.IO) {
            try {
                val clip = File.createTempFile("recognition-", ".m4a", context.cacheDir)
                try {
                    val exported = withTimeoutOrNull(30_000) {
                        exportAudio(uri, clip)
                        true
                    }
                    if (exported == null || clip.length() !in 1L..10_000_000L) {
                        Recognition.InvalidFile
                    } else {
                        api.recognize(clip, token)
                    }
                } finally {
                    clip.delete()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Recognition.InvalidFile
            }
        }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun exportAudio(uri: Uri, output: File) = withContext(Dispatchers.Main.immediate) {
        val media = MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setEndPositionMs(12_000).build()
            ).build()
        val item = EditedMediaItem.Builder(media).setRemoveVideo(true).build()
        suspendCancellableCoroutine<Unit> { continuation ->
            val transformer = Transformer.Builder(context)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) {
                        continuation.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition, result: ExportResult, exception: ExportException
                    ) {
                        continuation.resumeWithException(exception)
                    }
                }).build()
            transformer.start(item, output.absolutePath)
            // Cancellation may come from a timeout thread. Transformer belongs to the main looper.
            continuation.invokeOnCancellation {
                android.os.Handler(transformer.applicationLooper).post { transformer.cancel() }
            }
        }
    }
}
