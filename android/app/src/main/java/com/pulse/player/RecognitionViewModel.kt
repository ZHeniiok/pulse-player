package com.pulse.player

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.pulse.player.recognition.*

open class RecognitionViewModel(application: Application) : AndroidViewModel(application) {
    private val recognizer = SongRecognizer(application)
    private val _recognition = MutableStateFlow<Recognition?>(null)
    val recognition = _recognition.asStateFlow()
    private var recognitionJob: Job? = null
    private sealed interface Source {
        class Clip(val uri: Uri) : Source
        class TikTok(val link: TikTokLink, val shared: Boolean) : Source
    }
    private var pending: Source? = null
    private val keys = AudDKeyStore(application)
    private var sessionToken: String? = null

    internal fun selectLink(link: TikTokLink, shared: Boolean) {
        dismissRecognition()
        pending = Source.TikTok(link, shared)
        _recognition.value = Recognition.ConfirmLink(link.url.toString())
    }

    internal fun retryAudio(token: String, clips: List<ByteArray>) {
        val current = PlaybackSession.id
        PlaybackSession.state.value = Recognition.Working
        recognitionJob?.cancel()
        recognitionJob = viewModelScope.launch {
            val api = AudD()
            val result = recognizePlayback(clips) {
                if (current != PlaybackSession.id) throw kotlinx.coroutines.CancellationException()
                api.recognize(it, token)
            }
            if (current == PlaybackSession.id) {
                if (result.isAccessError()) PlaybackSession.retainForRetry(clips)
                PlaybackSession.state.value = result
            }
        }
    }

    fun selectClip(uri: Uri?, shared: Boolean) {
        dismissRecognition()
        if (uri == null || uri.scheme != "content" || uri.authority.isNullOrBlank()) {
            _recognition.value = Recognition.InvalidFile
            return
        }
        pending = Source.Clip(uri)
        // A different app can send an intent without a tap on our file picker.
        if (shared) _recognition.value = Recognition.Confirm else identifyClip()
    }

    fun playbackLink(): Uri? = (pending as? Source.TikTok)?.link?.let { Uri.parse(it.url.toString()) }

    fun fromShareSheet() = (pending as? Source.TikTok)?.shared == true

    fun playbackToken(input: String?): String {
        if (input != null) sessionToken = input.trim()
        return sessionToken ?: keys.read()
    }

    fun identifyClip(token: String? = null) {
        val source = pending ?: return
        val key = playbackToken(token)
        recognitionJob?.cancel()
        _recognition.value = Recognition.Working
        recognitionJob = viewModelScope.launch {
            _recognition.value = when (source) {
                is Source.Clip -> recognizer.identify(source.uri, key)
                is Source.TikTok -> recognizer.identify(source.link, key)
            }
        }
    }

    fun dismissRecognition() {
        recognitionJob?.cancel()
        sessionToken = null
        pending = null
        _recognition.value = null
    }
}
