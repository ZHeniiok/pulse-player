package com.pulse.player

import com.pulse.player.ui.i18n.*

import android.app.Application
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PulseApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _engineReady = MutableStateFlow(false)
    val engineReady: StateFlow<Boolean> = _engineReady.asStateFlow()

    private val _engineError = MutableStateFlow<String?>(null)
    val engineError: StateFlow<String?> = _engineError.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        initDownloadEngine()
    }

    fun initDownloadEngine() {
        appScope.launch {
            try {
                YoutubeDL.getInstance().init(this@PulseApplication)
                FFmpeg.getInstance().init(this@PulseApplication)
                _engineReady.value = true
                _engineError.value = null
                // Silently update yt-dlp in background so YouTube never blocks outdated versions
                runCatching {
                    YoutubeDL.getInstance().updateYoutubeDL(
                        this@PulseApplication,
                        YoutubeDL.UpdateChannel.STABLE
                    )
                }
            } catch (e: Exception) {
                Log.e("PulseApplication", "Failed to initialize yt-dlp/ffmpeg", e)
                _engineError.value = e.localizedMessage ?: CopyText.Engine.text(playerLanguage)
            }
        }
    }
}
