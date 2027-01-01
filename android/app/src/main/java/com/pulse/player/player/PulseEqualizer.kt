package com.pulse.player.player

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.Equalizer
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.StateFlow

object PulseEqualizer {
    private const val PREFS_NAME = "pulse_equalizer"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_PRESET = "preset"
    private const val KEY_CUSTOM_LEVELS = "custom_levels_mb"

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val controller = EqualizerController { sessionId ->
        AndroidEqualizerEngine.create(sessionId)
    }

    val state: StateFlow<EqualizerState> = controller.state

    fun attach(context: Context, owner: Any, initialSessionId: Int = 0) {
        val prefs = SharedPreferencesEqualizerPreferences(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        )
        runOnMain {
            controller.attach(preferences = prefs, owner = owner, initialSessionId = initialSessionId)
        }
    }

    fun detach(owner: Any) {
        runOnMain {
            controller.detach(owner)
        }
    }

    fun onAudioSessionIdChanged(audioSessionId: Int) {
        runOnMain {
            controller.onAudioSessionIdChanged(audioSessionId)
        }
    }

    fun setEnabled(enabled: Boolean) {
        runOnMain {
            controller.setEnabled(enabled)
        }
    }

    fun selectPreset(preset: EqualizerPreset) {
        runOnMain {
            controller.selectPreset(preset)
        }
    }

    fun setBandLevelMb(bandIndex: Int, levelMb: Int) {
        runOnMain {
            controller.setBandLevelMb(bandIndex, levelMb)
        }
    }

    fun setBandLevelDb(bandIndex: Int, levelDb: Float) {
        runOnMain {
            controller.setBandLevelDb(bandIndex, levelDb)
        }
    }

    fun resetFlat() {
        runOnMain {
            controller.resetFlat()
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}

private class SharedPreferencesEqualizerPreferences(
    private val sharedPreferences: SharedPreferences
) : EqualizerPreferences {

    override fun getEnabled(): Boolean {
        return try {
            sharedPreferences.getBoolean(KEY_ENABLED, false)
        } catch (_: ClassCastException) {
            false
        }
    }

    override fun getPresetKey(): String? {
        return try {
            sharedPreferences.getString(KEY_PRESET, EqualizerPreset.FLAT.key)
        } catch (_: ClassCastException) {
            EqualizerPreset.FLAT.key
        }
    }

    override fun getCustomLevelsRaw(): String? {
        return try {
            sharedPreferences.getString(KEY_CUSTOM_LEVELS, "")
        } catch (_: ClassCastException) {
            ""
        }
    }

    override fun save(enabled: Boolean, presetKey: String, customLevelsRaw: String) {
        sharedPreferences.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_PRESET, presetKey)
            .putString(KEY_CUSTOM_LEVELS, customLevelsRaw)
            .apply()
    }

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_PRESET = "preset"
        const val KEY_CUSTOM_LEVELS = "custom_levels_mb"
    }
}

private class AndroidEqualizerEngine private constructor(
    private val equalizer: Equalizer
) : EqualizerEngine {

    override val bandCount: Int
        get() = equalizer.numberOfBands.toInt()

    override val minLevelMb: Int
        get() = equalizer.bandLevelRange[0].toInt()

    override val maxLevelMb: Int
        get() = equalizer.bandLevelRange[1].toInt()

    override fun getCenterFreqMilliHz(bandIndex: Int): Int {
        return equalizer.getCenterFreq(bandIndex.toShort())
    }

    override fun getBandLevelMb(bandIndex: Int): Int {
        return equalizer.getBandLevel(bandIndex.toShort()).toInt()
    }

    override fun setBandLevelMb(bandIndex: Int, levelMb: Int) {
        val clamped = EqualizerMath.clampLevelMb(levelMb, minLevelMb, maxLevelMb)
        equalizer.setBandLevel(bandIndex.toShort(), clamped.toShort())
    }

    override fun setEnabled(enabled: Boolean) {
        val status = equalizer.setEnabled(enabled)
        if (status != android.media.audiofx.AudioEffect.SUCCESS) {
            throw IllegalStateException("Equalizer setEnabled($enabled) failed with status $status")
        }
    }

    override fun release() {
        equalizer.release()
    }

    companion object {
        fun create(audioSessionId: Int): AndroidEqualizerEngine {
            if (audioSessionId <= 0) {
                throw EqualizerEngineUnsupportedException("Invalid audio session id: $audioSessionId")
            }
            val eq = try {
                Equalizer(0, audioSessionId)
            } catch (e: UnsupportedOperationException) {
                throw EqualizerEngineUnsupportedException("Equalizer not supported", e)
            } catch (e: IllegalArgumentException) {
                throw EqualizerEngineUnsupportedException("Invalid audio session for equalizer", e)
            }
            return try {
                if (eq.numberOfBands <= 0 || eq.bandLevelRange.size < 2) {
                    throw EqualizerEngineUnsupportedException("Device reported no equalizer bands")
                }
                AndroidEqualizerEngine(eq)
            } catch (t: Throwable) {
                try {
                    eq.release()
                } catch (_: Throwable) {
                }
                throw t
            }
        }
    }
}
