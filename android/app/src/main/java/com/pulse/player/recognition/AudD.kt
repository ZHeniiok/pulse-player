package com.pulse.player.recognition

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

sealed interface Recognition {
    data object Confirm : Recognition
    data class ConfirmLink(val url: String) : Recognition
    data class LinkFailure(val noMatch: Boolean) : Recognition
    data object Working : Recognition
    data object Listening : Recognition
    data object CaptureFailed : Recognition
    data object Silent : Recognition
    enum class Source { AUDIO, TIKTOK }
    data class Match(
        val title: String, val artist: String, val source: Source = Source.AUDIO
    ) : Recognition
    data object NoMatch : Recognition
    data object InvalidFile : Recognition
    data object KeyRequired : Recognition
    data object TokenError : Recognition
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

    internal fun request(page: TikTokPage, token: String): Request {
        val target = page.sound ?: page.link.url
        return request(token, MultipartBody.Builder().addFormDataPart("url", target.toString()))
    }

    private fun request(token: String, fields: MultipartBody.Builder): Request {
        val form = fields.setType(MultipartBody.FORM)
            .addFormDataPart("api_token", token.trim().ifEmpty { "test" })
            .build()
        return Request.Builder().url("https://api.audd.io/").post(form).build()
    }

    suspend fun recognize(clip: File, token: String): Recognition = execute(request(clip, token))

    suspend fun recognize(page: TikTokPage, token: String): Recognition =
        linkResult(execute(request(page, token)), page.hint)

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

internal fun linkResult(result: Recognition, hint: Recognition.Match? = null): Recognition = when {
    result is Recognition.Match -> result
    hint != null -> hint
    result == Recognition.TokenError || result == Recognition.KeyRequired -> result
    else -> Recognition.LinkFailure(noMatch = result == Recognition.NoMatch)
}

internal fun parseResponse(httpCode: Int, body: String): Recognition {
    if (httpCode in listOf(401, 402, 403, 429)) return Recognition.TokenError
    if (httpCode == 413) return Recognition.InvalidFile
    if (httpCode >= 500) return Recognition.Unavailable
    return try {
        val data = Json.parseToJsonElement(body).jsonObject
        if (data["status"]?.jsonPrimitive?.content != "success" || httpCode !in 200..299) {
            return when (data["error"]?.jsonObject?.get("error_code")?.jsonPrimitive?.intOrNull) {
                19 -> Recognition.KeyRequired
                900, 901, 902 -> Recognition.TokenError
                300 -> Recognition.NoMatch
                400, 500 -> Recognition.InvalidFile
                else -> Recognition.Unavailable
            }
        }
        val result = data["result"] ?: return Recognition.Unavailable
        if (result == JsonNull) return Recognition.NoMatch
        val title = result.jsonObject["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        val artist = result.jsonObject["artist"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        if (title.isBlank()) Recognition.Unavailable else Recognition.Match(title, artist)
    } catch (_: IllegalArgumentException) {
        Recognition.Unavailable
    }
}
