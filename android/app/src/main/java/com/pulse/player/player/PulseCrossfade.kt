package com.pulse.player.player

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * SharedPreferences-backed crossfade duration setting exposed as a StateFlow.
 * 0 = off (default), 1..12 = crossfade duration in seconds.
 */
object PulseCrossfade {
    private const val PREFS_NAME = "pulse_crossfade"
    private const val KEY_DURATION_SECONDS = "duration_seconds"

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val _durationSeconds = MutableStateFlow(CrossfadeMath.DEFAULT_DURATION_SECONDS)
    val durationSeconds: StateFlow<Int> = _durationSeconds.asStateFlow()

    private var ownerToken: Any? = null
    private var prefs: SharedPreferences? = null
    private var applyCallback: ((Int) -> Unit)? = null

    fun attach(
        context: Context,
        owner: Any,
        onDurationChanged: (Int) -> Unit
    ) {
        val appPrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val restored = readFromPrefs(appPrefs)
        ownerToken = owner
        prefs = appPrefs
        applyCallback = onDurationChanged
        _durationSeconds.value = restored
        dispatchApply(restored)
    }

    fun detach(owner: Any) {
        if (ownerToken === owner) {
            ownerToken = null
            prefs = null
            applyCallback = null
        }
    }

    fun setDurationSeconds(seconds: Int) {
        val normalized = CrossfadeMath.normalizeSeconds(seconds)
        if (_durationSeconds.value == normalized && prefs != null) {
            return
        }
        _durationSeconds.value = normalized
        prefs?.edit()?.putInt(KEY_DURATION_SECONDS, normalized)?.apply()
        dispatchApply(normalized)
    }

    private fun dispatchApply(seconds: Int) {
        val callback = applyCallback ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            callback(seconds)
        } else {
            mainHandler.post {
                if (applyCallback === callback) {
                    callback(seconds)
                }
            }
        }
    }

    private fun readFromPrefs(sharedPreferences: SharedPreferences): Int {
        val raw = try {
            sharedPreferences.getInt(KEY_DURATION_SECONDS, CrossfadeMath.DEFAULT_DURATION_SECONDS)
        } catch (_: ClassCastException) {
            CrossfadeMath.DEFAULT_DURATION_SECONDS
        }
        return CrossfadeMath.normalizeSeconds(raw)
    }
}
