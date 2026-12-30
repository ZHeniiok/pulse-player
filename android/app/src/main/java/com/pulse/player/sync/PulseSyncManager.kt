package com.pulse.player.sync

import com.pulse.player.ui.i18n.*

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
    private val context: Context,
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
            return@withContext Result.failure(IllegalArgumentException(CopyText.Server.text(context.playerLanguage)))
        }
        _state.update { it.copy(isSyncing = true, errorText = null, statusText = CopyText.Connecting.text(context.playerLanguage)) }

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
                    val err = obj?.get("error")?.jsonPrimitive?.content ?: CopyText.Connection.text(context.playerLanguage) + " (${resp.code})"
                    throw IllegalStateException(err)
                }
                val token = obj?.get("token")?.jsonPrimitive?.content
                    ?: throw IllegalStateException(CopyText.NoToken.text(context.playerLanguage))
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
                        statusText = CopyText.Signed.text(context.playerLanguage) + " $cleanUser",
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
                    errorText = err.localizedMessage ?: CopyText.Connection.text(context.playerLanguage)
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
            return@withContext Result.failure(IllegalStateException(CopyText.Login.text(context.playerLanguage)))
        }

        _state.update { it.copy(isSyncing = true, errorText = null, statusText = CopyText.ListPC.text(context.playerLanguage)) }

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
                    it.copy(statusText = CopyText.ToPC.text(context.playerLanguage) + " (${idx + 1}/${toUpload.size}) · ${track.title}")
                }
                if (uploadTrack(baseUrl, token, track)) {
                    uploadedCount++
                }
            }

            // 2. Download PC -> Phone
            val toDownload = remoteTracks.filter { it.id !in localIds }
            toDownload.forEachIndexed { idx, dto ->
                _state.update {
                    it.copy(statusText = CopyText.FromPC.text(context.playerLanguage) + " (${idx + 1}/${toDownload.size}) · ${dto.title}")
                }
                if (downloadTrack(baseUrl, token, dto)) {
                    downloadedCount++
                }
            }

            val summary = when {
                uploadedCount == 0 && downloadedCount == 0 -> CopyText.Current.text(context.playerLanguage)
                else -> CopyText.Done.text(context.playerLanguage) + "  ↑ $uploadedCount  ↓ $downloadedCount"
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
                    errorText = err.localizedMessage ?: CopyText.SyncError.text(context.playerLanguage)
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
            if (!resp.isSuccessful) throw IllegalStateException(CopyText.ServerError.text(context.playerLanguage) + " (${resp.code})")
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
