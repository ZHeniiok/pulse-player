package com.pulse.player.ui.theme

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * SharedPreferences-backed UI preference for lightweight visuals, exposed as a StateFlow.
 */
object PulseVisualPreferences {
    private const val PREFS_NAME = "pulse_visual_prefs"
    private const val KEY_LIGHTWEIGHT_VISUALS = "lightweight_visuals"

    private val _lightweightVisuals = MutableStateFlow(false)
    val lightweightVisuals: StateFlow<Boolean> = _lightweightVisuals.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val appPrefs = runCatching {
                context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }.getOrNull()
            _lightweightVisuals.value = appPrefs?.let {
                try {
                    it.getBoolean(KEY_LIGHTWEIGHT_VISUALS, false)
                } catch (_: ClassCastException) {
                    false
                }
            } ?: false
            loaded = true
        }
    }

    fun setLightweightVisuals(context: Context, enabled: Boolean) {
        loaded = true
        _lightweightVisuals.value = enabled
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_LIGHTWEIGHT_VISUALS, enabled)
                .apply()
        }
    }
}

fun isSystemAnimatorScaleZero(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}
