package com.pulse.player.sync

import android.content.Context
import com.pulse.player.data.Track
import com.pulse.player.data.TrackRepository
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.playerLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

data class SyncUiState(
    val serverUrl: String = "http://192.168.1.100:8787",
    val username: String = "",
    val isLoggedIn: Boolean = false,
    val isSyncing: Boolean = false,
    val statusText: String = "",
    val errorText: String? = null
)

class PulseSyncManager(
    private val context: Context,
    private val repository: TrackRepository
) {
    private val prefs = context.getSharedPreferences("pulse_sync_prefs", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val operationMutex = Mutex()
    private val client = PulseSyncEngine.createSyncHttpClient()

    private val trackStore = object : SyncTrackStore {
        override val audioDir: File get() = repository.audioDir
        override val artworkDir: File get() = repository.artworkDir
        override fun allTracks(): List<Track> = repository.allTracks.value
        override suspend fun addTrack(track: Track) {
            repository.addTrack(track)
        }
        override suspend fun mergeSynced(expected: Track, merged: Track): Boolean {
            return repository.mergeSynced(expected, merged)
        }
    }

    private val engine = PulseSyncEngine(trackStore, client)

    private val _state = MutableStateFlow(
        SyncUiState(
            serverUrl = prefs.getString("server_url", "http://192.168.1.100:8787") ?: "http://192.168.1.100:8787",
            username = prefs.getString("username", "") ?: "",
            isLoggedIn = !prefs.getString("token", "").isNullOrBlank()
        )
    )
    val state: StateFlow<SyncUiState> = _state.asStateFlow()

    private fun getToken(): String = prefs.getString("token", "") ?: ""

    suspend fun authenticate(
        rawServerUrl: String,
        username: String,
        password: String,
        isRegister: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!operationMutex.tryLock()) {
            return@withContext Result.failure(PulseSyncEngine.SyncAlreadyInProgressException())
        }
        try {
            val baseUrl = try {
                SyncUrlPolicy.normalizeAndValidate(rawServerUrl)
            } catch (err: IllegalArgumentException) {
                val msg = if (rawServerUrl.isBlank()) {
                    CopyText.Server.text(context.playerLanguage)
                } else {
                    err.message ?: CopyText.Server.text(context.playerLanguage)
                }
                _state.update { it.copy(errorText = msg) }
                return@withContext Result.failure(IllegalArgumentException(msg))
            }

            val baseHttpUrl = baseUrl.toHttpUrlOrNull()
                ?: return@withContext Result.failure(IllegalArgumentException(CopyText.Server.text(context.playerLanguage)))

            _state.update {
                it.copy(
                    isSyncing = true,
                    errorText = null,
                    statusText = CopyText.Connecting.text(context.playerLanguage)
                )
            }

            runCatching {
                val endpoint = baseHttpUrl.newBuilder()
                    .addPathSegments("api/auth")
                    .addPathSegment(if (isRegister) "register" else "login")
                    .build()
                val payload = """{"username":${json.encodeToString(username.trim())},"password":${json.encodeToString(password)}}"""
                val req = Request.Builder()
                    .url(endpoint)
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    if (!resp.isSuccessful) {
                        val err = obj?.get("error")?.jsonPrimitive?.content
                            ?: (CopyText.Connection.text(context.playerLanguage) + " (${resp.code})")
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
        } finally {
            operationMutex.unlock()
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
        if (!operationMutex.tryLock()) {
            return@withContext Result.failure(PulseSyncEngine.SyncAlreadyInProgressException())
        }
        try {
            val rawServerUrl = _state.value.serverUrl
            val token = getToken()
            if (rawServerUrl.isBlank() || token.isBlank()) {
                return@withContext Result.failure(IllegalStateException(CopyText.Login.text(context.playerLanguage)))
            }

            _state.update {
                it.copy(
                    isSyncing = true,
                    errorText = null,
                    statusText = CopyText.ListPC.text(context.playerLanguage)
                )
            }

            val result = engine.sync(rawServerUrl, token) { progress ->
                val status = when {
                    progress.startsWith("upload:") -> {
                        val rest = progress.removePrefix("upload:")
                        val count = rest.substringBefore(':')
                        val title = rest.substringAfter(':', "")
                        CopyText.ToPC.text(context.playerLanguage) + " ($count) · $title"
                    }
                    progress.startsWith("download:") -> {
                        val rest = progress.removePrefix("download:")
                        val count = rest.substringBefore(':')
                        val title = rest.substringAfter(':', "")
                        CopyText.FromPC.text(context.playerLanguage) + " ($count) · $title"
                    }
                    else -> progress
                }
                _state.update { it.copy(statusText = status) }
            }

            result.fold(
                onSuccess = { report ->
                    val summary = formatSummary(report)
                    val issueText = formatIssues(report)
                    _state.update {
                        it.copy(
                            isSyncing = false,
                            statusText = summary,
                            errorText = issueText
                        )
                    }
                    Result.success(summary)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: CopyText.SyncError.text(context.playerLanguage)
                    _state.update {
                        it.copy(
                            isSyncing = false,
                            statusText = "",
                            errorText = msg
                        )
                    }
                    Result.failure(err)
                }
            )
        } finally {
            operationMutex.unlock()
        }
    }

    private fun formatSummary(report: SyncReport): String {
        val lang = context.playerLanguage
        val totalChanges = report.uploaded + report.downloaded + report.mergedLocal + report.patchedRemote
        val base = if (totalChanges == 0 && !report.hasIssues) {
            CopyText.Current.text(lang)
        } else {
            buildString {
                append(CopyText.Done.text(lang))
                append("  ↑ ")
                append(report.uploaded)
                append("  ↓ ")
                append(report.downloaded)
                val syncedUpdates = report.mergedLocal + report.patchedRemote
                if (syncedUpdates > 0) {
                    append("  ↻ ")
                    append(syncedUpdates)
                }
            }
        }
        val issueCount = report.errors.size + report.conflicts.size
        return if (issueCount > 0) {
            "$base · $issueCount issue(s)"
        } else {
            base
        }
    }

    private fun formatIssues(report: SyncReport): String? {
        if (!report.hasIssues) return null
        val all = report.conflicts + report.errors
        val preview = all.take(3).joinToString("; ")
        return if (all.size > 3) {
            "$preview (+${all.size - 3} more)"
        } else {
            preview
        }
    }
}
