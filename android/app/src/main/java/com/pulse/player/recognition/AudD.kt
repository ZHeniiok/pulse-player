package com.pulse.player.recognition

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

enum class LinkProblem { PAGE, HTTP, DOWNLOAD, LARGE, AUDIO, NO_MATCH }

sealed interface Recognition {
    data object Confirm : Recognition
    data class ConfirmLink(val url: String) : Recognition
    data class LinkFailure(val problem: LinkProblem, val status: Int? = null) : Recognition
    data object Working : Recognition
    data object Listening : Recognition
    data object CaptureFailed : Recognition
    data object Silent : Recognition
    data object Conflict : Recognition
    data class Match(
        val title: String, val artist: String, val tentative: Boolean = false, val cover: String? = null
    ) : Recognition
    data object NoMatch : Recognition
    data object InvalidFile : Recognition
    data object KeyRequired : Recognition
    data object TokenError : Recognition
    data object Quota : Recognition
    data object AccessDenied : Recognition
    data object Unavailable : Recognition
}

internal class AudD(http: OkHttpClient = OkHttpClient()) {
    private val client = http.newBuilder()
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    internal fun request(clip: File, token: String): Request {
        return request(token, MultipartBody.Builder()
            .addFormDataPart("file", "clip.m4a", clip.asRequestBody("audio/mp4".toMediaType())))
    }

    internal fun request(wav: ByteArray, token: String): Request =
        request(token, MultipartBody.Builder()
            .addFormDataPart("file", "sample.wav", wav.toRequestBody("audio/wav".toMediaType())))

    suspend fun recognize(wav: ByteArray, token: String): Recognition = execute(request(wav, token))

    private fun request(token: String, fields: MultipartBody.Builder): Request {
        val form = fields.setType(MultipartBody.FORM)
            .addFormDataPart("return", "apple_music,spotify")
            .addFormDataPart("api_token", token.trim().ifEmpty { "test" })
            .build()
        return Request.Builder().url("https://api.audd.io/").post(form).build()
    }

    suspend fun recognize(clip: File, token: String): Recognition = execute(request(clip, token))

    private suspend fun execute(request: Request): Recognition =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resume(Recognition.Unavailable)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use { parseResponse(it.code, it.body?.string().orEmpty()) }
                    } catch (_: IOException) {
                        Recognition.Unavailable
                    }
                    continuation.resume(result)
                }
            })
        }
}

internal fun linkResult(result: Recognition): Recognition = when {
    result is Recognition.Match -> result.copy(tentative = true)
    result.isAccessError() || result == Recognition.Unavailable -> result
    result == Recognition.NoMatch -> Recognition.LinkFailure(LinkProblem.NO_MATCH)
    else -> Recognition.LinkFailure(LinkProblem.AUDIO)
}

internal fun Recognition.isAccessError() = this == Recognition.TokenError || this == Recognition.KeyRequired ||
    this == Recognition.Quota || this == Recognition.AccessDenied

internal fun parseResponse(httpCode: Int, body: String): Recognition {
    val statusError = when (httpCode) {
        401 -> Recognition.TokenError
        402, 429 -> Recognition.Quota
        403 -> Recognition.AccessDenied
        else -> Recognition.Unavailable
    }
    if (httpCode == 413) return Recognition.InvalidFile
    if (httpCode >= 500) return Recognition.Unavailable
    return try {
        val data = Json.parseToJsonElement(body).jsonObject
        if (data["status"]?.jsonPrimitive?.content != "success" || httpCode !in 200..299) {
            return when (data["error"]?.jsonObject?.get("error_code")?.jsonPrimitive?.intOrNull) {
                19 -> Recognition.KeyRequired
                900 -> Recognition.TokenError
                901 -> Recognition.Quota
                902 -> Recognition.AccessDenied
                600 -> Recognition.InvalidFile
                300 -> Recognition.NoMatch
                400, 500 -> Recognition.InvalidFile
                else -> statusError
            }
        }
        val result = data["result"] ?: return Recognition.Unavailable
        if (result == JsonNull) return Recognition.NoMatch
        val title = result.jsonObject["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        val artist = result.jsonObject["artist"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        if (title.isBlank()) Recognition.Unavailable else Recognition.Match(title, artist, cover = albumCover(result.jsonObject))
    } catch (_: IllegalArgumentException) {
        statusError
    }
}

private fun albumCover(result: JsonObject): String? {
    val album = (result["spotify"] as? JsonObject)?.get("album") as? JsonObject
    val images = album?.get("images") as? JsonArray
    val artwork = (result["apple_music"] as? JsonObject)?.get("artwork") as? JsonObject
    val candidates = images.orEmpty().map { it as? JsonObject } + artwork
    for (image in candidates) {
        val url = (image?.get("url") as? JsonPrimitive)?.contentOrNull
            ?.replace("{w}", "512")?.replace("{h}", "512")?.toHttpUrlOrNull() ?: continue
        if (url.isHttps && url.port == 443 && url.username.isEmpty() && url.password.isEmpty() &&
            (url.host == "i.scdn.co" || url.host.endsWith(".mzstatic.com"))) return url.toString()
    }
    return null
}
