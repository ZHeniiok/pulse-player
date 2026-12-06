package com.pulse.player.sync

import android.content.Context
import com.pulse.player.data.Track
import com.pulse.player.data.TrackRepository
import com.pulse.player.data.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

data class SyncUiState(
    val serverUrl: String = "http://192.168.1.100:8787",
    val username: String = "",
    val isLoggedIn: Boolean = false,
    val isSyncing: Boolean = false,
    val statusText: String = "",
    val errorText: String? = null
)

@Serializable
private data class RemoteTrackDto(
    val id: String,
    val title: String,
    val artist: String,
    val source: String = "LOCAL",
    val durationMs: Long = 0L,
    val addedAt: Long = 0L,
    val isFavorite: Boolean = false,
    val originalUrl: String = "",
    val hasArtwork: Boolean = false
)

@Serializable
private data class RemoteTracksResponse(
    val tracks: List<RemoteTrackDto> = emptyList()
)

@Serializable
private data class UploadMetaDto(
    val id: String,
    val title: String,
    val artist: String,
    val source: String,
    val durationMs: Long,
    val addedAt: Long,
    val isFavorite: Boolean,
    val originalUrl: String
)

class PulseSyncManager(
    context: Context,
    private val repository: TrackRepository
) {
    private val prefs = context.getSharedPreferences("pulse_sync_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(
        SyncUiState(
            serverUrl = prefs.getString("server_url", "http://192.168.1.100:8787") ?: "http://192.168.1.100:8787",
            username = prefs.getString("username", "") ?: "",
            isLoggedIn = !prefs.getString("token", "").isNullOrBlank()
        )
    )
    val state: StateFlow<SyncUiState> = _state.asStateFlow()

    private fun getToken(): String = prefs.getString("token", "") ?: ""

    private fun normalizeUrl(raw: String): String {
        var trimmed = raw.trim().trimEnd('/')
        if (trimmed.isNotEmpty() && !trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            trimmed = "http://$trimmed"
        }
        return trimmed
    }

    suspend fun authenticate(
        rawServerUrl: String,
        username: String,
        password: String,
        isRegister: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeUrl(rawServerUrl)
        if (baseUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Ð’Ð²ÐµÐ´Ð¸ Ð°Ð´Ñ€ÐµÑÑƒ ÑÐµÑ€Ð²ÐµÑ€Ð° ÐŸÐš"))
        }
        _state.update { it.copy(isSyncing = true, errorText = null, statusText = "ÐŸÑ–Ð´ÐºÐ»ÑŽÑ‡ÐµÐ½Ð½Ñ Ð´Ð¾ ÐŸÐš...") }

        runCatching {
            val endpoint = if (isRegister) "$baseUrl/api/auth/register" else "$baseUrl/api/auth/login"
            val payload = """{"username":${json.encodeToString(username.trim())},"password":${json.encodeToString(password)}}"""
            val req = Request.Builder()
                .url(endpoint)
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                if (!resp.isSuccessful) {
                    val err = obj?.get("error")?.jsonPrimitive?.content ?: "ÐŸÐ¾Ð¼Ð¸Ð»ÐºÐ° Ð¿Ñ–Ð´ÐºÐ»ÑŽÑ‡ÐµÐ½Ð½Ñ (${resp.code})"
                    throw IllegalStateException(err)
                }
                val token = obj?.get("token")?.jsonPrimitive?.content
                    ?: throw IllegalStateException("Ð¡ÐµÑ€Ð²ÐµÑ€ Ð½Ðµ Ð¿Ð¾Ð²ÐµÑ€Ð½ÑƒÐ² Ñ‚Ð¾ÐºÐµÐ½")
                val cleanUser = obj["username"]?.jsonPrimitive?.content ?: username.trim()

                prefs.edit()
                    .putString("server_url", baseUrl)
                    .putString("username", cleanUser)
                    .putString("token", token)
                    .apply()

                _state.update {
                    it.copy(
                        serverUrl = baseUrl,
                        username = cleanUser,
                        isLoggedIn = true,
                        isSyncing = false,
                        statusText = "Ð£Ð²Ñ–Ð¹ÑˆÐ»Ð¸ ÑÐº $cleanUser",
                        errorText = null
                    )
                }
                cleanUser
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isSyncing = false,
                    statusText = "",
                    errorText = err.localizedMessage ?: "ÐÐµ Ð²Ð´Ð°Ð»Ð¾ÑÑ Ð¿Ñ–Ð´ÐºÐ»ÑŽÑ‡Ð¸Ñ‚Ð¸ÑÑŒ Ð´Ð¾ ÐŸÐš"
                )
            }
        }
    }

    fun logout() {
        prefs.edit().remove("token").remove("username").apply()
        _state.update {
            it.copy(
                username = "",
                isLoggedIn = false,
                statusText = "",
                errorText = null
            )
        }
    }

    suspend fun syncNow(): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeUrl(_state.value.serverUrl)
        val token = getToken()
        if (baseUrl.isBlank() || token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Ð¡Ð¿Ð¾Ñ‡Ð°Ñ‚ÐºÑƒ ÑƒÐ²Ñ–Ð¹Ð´Ð¸ Ð² Ð°ÐºÐ°ÑƒÐ½Ñ‚"))
        }

        _state.update { it.copy(isSyncing = true, errorText = null, statusText = "ÐžÑ‚Ñ€Ð¸Ð¼Ð°Ð½Ð½Ñ ÑÐ¿Ð¸ÑÐºÑƒ Ñ‚Ñ€ÐµÐºÑ–Ð² Ð· ÐŸÐš...") }

        runCatching {
            val remoteTracks = fetchRemoteTracks(baseUrl, token)
            val remoteIds = remoteTracks.map { it.id }.toSet()
            val localTracks = repository.tracks.value
            val localIds = localTracks.map { it.id }.toSet()

            var uploadedCount = 0
            var downloadedCount = 0

            // 1. Upload Phone -> PC
            val toUpload = localTracks.filter { it.id !in remoteIds }
            toUpload.forEachIndexed { idx, track ->
                _state.update {
                    it.copy(statusText = "Ð’Ñ–Ð´Ð¿Ñ€Ð°Ð²ÐºÐ° Ð½Ð° ÐŸÐš (${idx + 1}/${toUpload.size}): ${track.title}")
                }
                if (uploadTrack(baseUrl, token, track)) {
                    uploadedCount++
                }
            }

            // 2. Download PC -> Phone
            val toDownload = remoteTracks.filter { it.id !in localIds }
            toDownload.forEachIndexed { idx, dto ->
                _state.update {
                    it.copy(statusText = "Ð—Ð°Ð²Ð°Ð½Ñ‚Ð°Ð¶ÐµÐ½Ð½Ñ Ð· ÐŸÐš (${idx + 1}/${toDownload.size}): ${dto.title}")
                }
                if (downloadTrack(baseUrl, token, dto)) {
                    downloadedCount++
                }
            }

            val summary = when {
                uploadedCount == 0 && downloadedCount == 0 -> "Ð£ÑÐµ Ð²Ð¶Ðµ ÑÐ¸Ð½Ñ…Ñ€Ð¾Ð½Ñ–Ð·Ð¾Ð²Ð°Ð½Ð¾!"
                else -> "Ð“Ð¾Ñ‚Ð¾Ð²Ð¾! â†‘ $uploadedCount Ð½Ð° ÐŸÐš, â†“ $downloadedCount Ð½Ð° Ñ‚ÐµÐ»ÐµÑ„Ð¾Ð½"
            }

            _state.update {
                it.copy(
                    isSyncing = false,
                    statusText = summary,
                    errorText = null
                )
            }
            summary
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isSyncing = false,
                    statusText = "",
                    errorText = err.localizedMessage ?: "ÐŸÐ¾Ð¼Ð¸Ð»ÐºÐ° ÑÐ¸Ð½Ñ…Ñ€Ð¾Ð½Ñ–Ð·Ð°Ñ†Ñ–Ñ—"
                )
            }
        }
    }

    private fun fetchRemoteTracks(baseUrl: String, token: String): List<RemoteTrackDto> {
        val req = Request.Builder()
            .url("$baseUrl/api/tracks")
            .header("Authorization", "Bearer $token")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("ÐŸÐ¾Ð¼Ð¸Ð»ÐºÐ° ÑÐµÑ€Ð²ÐµÑ€Ð°: ${resp.code}")
            val body = resp.body?.string().orEmpty()
            return json.decodeFromString<RemoteTracksResponse>(body).tracks
        }
    }

    private fun uploadTrack(baseUrl: String, token: String, track: Track): Boolean {
        val audioFile = File(track.audioPath)
        if (!audioFile.exists()) return false

        val metaJson = json.encodeToString(
            UploadMetaDto(
                id = track.id,
                title = track.title,
                artist = track.artist,
                source = track.source.name,
                durationMs = track.durationMs,
                addedAt = track.addedAt,
                isFavorite = track.isFavorite,
                originalUrl = track.originalUrl
            )
        )

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("meta", metaJson)
            .addFormDataPart(
                "audio",
                audioFile.name,
                audioFile.asRequestBody("audio/mp4".toMediaType())
            )

        track.artworkPath?.let { artPath ->
            val artFile = File(artPath)
            if (artFile.exists()) {
                multipart.addFormDataPart(
                    "artwork",
                    artFile.name,
                    artFile.asRequestBody("image/jpeg".toMediaType())
                )
            }
        }

        val req = Request.Builder()
            .url("$baseUrl/api/sync/upload")
            .header("Authorization", "Bearer $token")
            .post(multipart.build())
            .build()

        return client.newCall(req).execute().use { it.isSuccessful }
    }

    private suspend fun downloadTrack(baseUrl: String, token: String, dto: RemoteTrackDto): Boolean {
        val audioFile = File(repository.audioDir, "${dto.id}.m4a")
        val audioReq = Request.Builder()
            .url("$baseUrl/api/tracks/${dto.id}/audio")
            .header("Authorization", "Bearer $token")
            .build()

        val audioOk = client.newCall(audioReq).execute().use { resp ->
            if (!resp.isSuccessful) return@use false
            val bytes = resp.body?.bytes() ?: return@use false
            audioFile.writeBytes(bytes)
            true
        }
        if (!audioOk) return false

        var artworkPath: String? = null
        if (dto.hasArtwork) {
            val artReq = Request.Builder()
                .url("$baseUrl/api/tracks/${dto.id}/artwork")
                .header("Authorization", "Bearer $token")
                .build()
            runCatching {
                client.newCall(artReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes()
                        if (bytes != null && bytes.isNotEmpty()) {
                            val artFile = File(repository.artworkDir, "${dto.id}.jpg")
                            artFile.writeBytes(bytes)
                            artworkPath = artFile.absolutePath
                        }
                    }
                }
            }
        }

        val source = runCatching { TrackSource.valueOf(dto.source) }.getOrDefault(TrackSource.LOCAL)
        repository.addTrack(
            Track(
                id = dto.id,
                title = dto.title,
                artist = dto.artist,
                source = source,
                audioPath = audioFile.absolutePath,
                artworkPath = artworkPath,
                durationMs = dto.durationMs,
                addedAt = if (dto.addedAt > 0L) dto.addedAt else System.currentTimeMillis(),
                isFavorite = dto.isFavorite,
                originalUrl = dto.originalUrl
            )
        )
        return true
    }
}
