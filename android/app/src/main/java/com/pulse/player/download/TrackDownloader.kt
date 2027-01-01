package com.pulse.player.download

import com.pulse.player.ui.i18n.*

import android.content.Context
import android.media.MediaMetadataRetriever
import com.pulse.player.data.DownloadState
import com.pulse.player.data.DownloadTask
import com.pulse.player.data.Track
import com.pulse.player.data.TrackRepository
import com.pulse.player.data.TrackSource
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

data class SearchResultItem(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val artworkUrl: String?,
    val url: String
)

class TrackDownloader(
    private val context: Context,
    private val repository: TrackRepository
) {
    private val spotifyResolver = SpotifyMetadataResolver(context)
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    companion object {
        private val URL_REGEX = Regex("""(?i)https?://[^\s<>"]+""")

        fun extractUrl(input: String): String? {
            return URL_REGEX.find(input.trim())?.value?.trimEnd('.', ',', ')', ']')
        }

        fun normalizeUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return ""
            val extracted = extractUrl(trimmed) ?: return ""
            val schemeEnd = extracted.indexOf("://")
            if (schemeEnd < 0) return extracted.trimEnd('/')
            val scheme = extracted.substring(0, schemeEnd).lowercase()
            val rest = extracted.substring(schemeEnd + 3)
            val hostEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            return if (hostEnd < 0) {
                "$scheme://${rest.lowercase()}"
            } else {
                val host = rest.substring(0, hostEnd).lowercase()
                val tail = rest.substring(hostEnd).trimEnd('/')
                "$scheme://$host$tail"
            }
        }

        fun detectSource(url: String): TrackSource {
            val lower = url.lowercase()
            return when {
                lower.contains("spotify.com") || lower.contains("spotify.link") -> TrackSource.SPOTIFY
                lower.contains("soundcloud.com") -> TrackSource.SOUNDCLOUD
                else -> TrackSource.YOUTUBE_MUSIC
            }
        }
    }

    suspend fun searchTracks(query: String, limit: Int = 5): List<SearchResultItem> =
        withContext(Dispatchers.IO) {
            val cleaned = query.trim()
            if (cleaned.isBlank()) return@withContext emptyList()
            val request = YoutubeDLRequest("ytsearch$limit:$cleaned").apply {
                addOption("--flat-playlist")
                addOption("--dump-json")
                addOption("--no-warnings")
            }
            val response = YoutubeDL.getInstance().execute(request)
            response.out.lines()
                .map { it.trim() }
                .filter { it.startsWith("{") }
                .mapNotNull { line ->
                    runCatching {
                        val obj = json.parseToJsonElement(line).jsonObject
                        val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val title = obj["title"]?.jsonPrimitive?.content ?: cleaned
                        val artist = obj["channel"]?.jsonPrimitive?.content
                            ?: obj["uploader"]?.jsonPrimitive?.content
                            ?: "YouTube"
                        val durationSec = obj["duration"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
                        val thumb = obj["thumbnail"]?.jsonPrimitive?.content
                            ?: obj["thumbnails"]?.jsonArray?.lastOrNull()
                                ?.jsonObject?.get("url")?.jsonPrimitive?.content
                        val rawUrl = obj["url"]?.jsonPrimitive?.content
                        val url = if (!rawUrl.isNullOrBlank() && rawUrl.startsWith("http")) {
                            rawUrl
                        } else {
                            "https://www.youtube.com/watch?v=$id"
                        }
                        SearchResultItem(
                            id = id,
                            title = title,
                            artist = artist,
                            durationMs = (durationSec * 1000.0).toLong(),
                            artworkUrl = thumb,
                            url = url
                        )
                    }.getOrNull()
                }
        }

    suspend fun download(
        rawInput: String,
        taskId: String,
        onUpdate: (DownloadTask.() -> DownloadTask) -> Unit
    ): Track = withContext(Dispatchers.IO) {
        val cleaned = rawInput.trim()
        if (cleaned.isBlank()) {
            throw IllegalArgumentException(CopyText.Input.text(context.playerLanguage))
        }

        val extractedUrl = extractUrl(cleaned)
        val isSearchQuery = extractedUrl == null
        val url = extractedUrl ?: cleaned
        val source = if (isSearchQuery) TrackSource.YOUTUBE_MUSIC else detectSource(url)

        onUpdate {
            copy(
                url = url,
                source = source,
                title = if (isSearchQuery) CopyText.Search.text(context.playerLanguage) + ": $cleaned" else CopyText.Info.text(context.playerLanguage),
                state = DownloadState.RESOLVING,
                statusText = if (isSearchQuery) CopyText.Searching.text(context.playerLanguage) else CopyText.Info.text(context.playerLanguage)
            )
        }

        val trackId = UUID.randomUUID().toString()
        var title: String
        var artist: String
        var artworkUrl: String?
        var durationMs = 0L
        val ytdlTarget: String

        if (!isSearchQuery && source == TrackSource.SPOTIFY) {
            val meta = spotifyResolver.resolve(url)
            title = meta.title
            artist = meta.artist
            artworkUrl = meta.artworkUrl
            durationMs = meta.durationMs
            val cleanQuery = "$artist - $title audio".replace("\"", "")
            ytdlTarget = "ytsearch1:$cleanQuery"
        } else {
            val queryTarget = if (isSearchQuery) "ytsearch1:$cleaned" else url
            val info = runCatching {
                YoutubeDL.getInstance().getInfo(queryTarget)
            }.getOrNull()

            title = info?.title?.takeIf { it.isNotBlank() }
                ?: if (isSearchQuery) cleaned else CopyText.Track.text(context.playerLanguage) + " ${trackId.take(6)}"
            artist = info?.uploader?.takeIf { it.isNotBlank() }
                ?: source.label
            artworkUrl = info?.thumbnail
            durationMs = (info?.duration ?: 0) * 1000L
            ytdlTarget = info?.webpageUrl?.takeIf { it.isNotBlank() } ?: queryTarget
        }

        onUpdate {
            copy(
                title = title,
                artist = artist,
                artworkUrl = artworkUrl,
                state = DownloadState.DOWNLOADING,
                progress = 0.05f,
                statusText = CopyText.Audio.text(context.playerLanguage)
            )
        }

        // Download artwork in parallel / upfront
        val artworkPath = artworkUrl?.let { downloadArtwork(it, trackId) }

        val outputTemplate = File(repository.audioDir, "$trackId.%(ext)s").absolutePath
        val request = YoutubeDLRequest(ytdlTarget).apply {
            addOption("-f", "bestaudio/best")
            addOption("-x")
            addOption("--audio-format", "m4a")
            addOption("--audio-quality", "0")
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("--no-warnings")
            addOption("-o", outputTemplate)
        }

        val track = runCancellableDownloadSteps(
            execute = {
                YoutubeDL.getInstance().execute(request, taskId) { progress, _, line ->
                    val fraction = if (progress >= 0f) (progress / 100f).coerceIn(0f, 1f) else 0.5f
                    val status = when {
                        line.contains("[ExtractAudio]", ignoreCase = true) ||
                            line.contains("ffmpeg", ignoreCase = true) -> CopyText.Convert.text(context.playerLanguage)
                        progress >= 0f -> CopyText.Progress.text(context.playerLanguage) + " ${progress.toInt()}%"
                        else -> CopyText.Audio.text(context.playerLanguage)
                    }
                    onUpdate {
                        copy(
                            progress = fraction,
                            statusText = status
                        )
                    }
                }
            },
            buildTrack = {
                val audioFile = repository.audioDir.listFiles()
                    ?.firstOrNull { it.name.startsWith(trackId) && it.isFile && it.length() > 0 }
                    ?: throw IllegalStateException(CopyText.Missing.text(context.playerLanguage))

                if (durationMs <= 0L) {
                    durationMs = extractDurationMs(audioFile)
                }

                Track(
                    id = trackId,
                    title = title,
                    artist = artist,
                    source = source,
                    audioPath = audioFile.absolutePath,
                    artworkPath = artworkPath,
                    durationMs = durationMs,
                    originalUrl = url
                )
            },
            addTrack = { repository.addTrack(it) },
            saveErrorMessage = { libraryStringsFor(context.playerLanguage).saveTrackError }
        )

        onUpdate {
            copy(
                progress = 1f,
                state = DownloadState.COMPLETED,
                statusText = CopyText.Done.text(context.playerLanguage)
            )
        }

        track
    }

    fun cancel(taskId: String): Boolean {
        return runCatching {
            YoutubeDL.getInstance().destroyProcessById(taskId)
        }.getOrDefault(false)
    }

    private fun downloadArtwork(url: String, trackId: String): String? {
        return runCatching {
            val req = Request.Builder().url(url).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                val file = File(repository.artworkDir, "$trackId.jpg")
                file.writeBytes(bytes)
                file.absolutePath
            }
        }.getOrNull()
    }

    private fun extractDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun updateYtDlp(): String = withContext(Dispatchers.IO) {
        val status = YoutubeDL.getInstance().updateYoutubeDL(
            context,
            YoutubeDL.UpdateChannel.STABLE
        )
        when (status) {
            YoutubeDL.UpdateStatus.DONE -> CopyText.Updated.text(context.playerLanguage)
            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> CopyText.Latest.text(context.playerLanguage)
            else -> CopyText.UpdateError.text(context.playerLanguage)
        }
    }
}

internal suspend fun <T> runCancellableDownloadSteps(
    execute: () -> Unit,
    buildTrack: () -> T,
    addTrack: suspend (T) -> Unit,
    saveErrorMessage: () -> String
): T {
    currentCoroutineContext().ensureActive()
    execute()
    currentCoroutineContext().ensureActive()
    val track = buildTrack()
    currentCoroutineContext().ensureActive()
    try {
        addTrack(track)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw IllegalStateException(saveErrorMessage(), e)
    }
    return track
}
