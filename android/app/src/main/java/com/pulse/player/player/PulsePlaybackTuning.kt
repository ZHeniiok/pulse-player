package com.pulse.player.player

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object PulsePlaybackTuning {
    private const val PREFS_NAME = "pulse_playback_tuning"
    private const val KEY_SPEED = "speed"
    private const val KEY_PITCH = "pitch_semitones"

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val _state = MutableStateFlow(PlaybackTuningMath.reset())
    val state: StateFlow<PlaybackTuningState> = _state.asStateFlow()

    private var ownerToken: Any? = null
    private var prefs: SharedPreferences? = null
    private var applyCallback: ((PlaybackTuningState) -> Unit)? = null

    fun attach(
        context: Context,
        owner: Any,
        applyToPlayer: (PlaybackTuningState) -> Unit
    ) {
        val appPrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val restored = readFromPrefs(appPrefs)
        ownerToken = owner
        prefs = appPrefs
        applyCallback = applyToPlayer
        _state.value = restored
        dispatchApply(restored)
    }

    fun detach(owner: Any) {
        if (ownerToken === owner) {
            ownerToken = null
            prefs = null
            applyCallback = null
        }
    }

    fun setSpeed(speed: Float) {
        update { PlaybackTuningMath.withSpeed(it, speed) }
    }

    fun stepSpeed(deltaSteps: Int) {
        update { PlaybackTuningMath.withSpeed(it, PlaybackTuningMath.stepSpeed(it.speed, deltaSteps)) }
    }

    fun setPitch(semitones: Int) {
        update { PlaybackTuningMath.withPitch(it, semitones) }
    }

    fun stepPitch(deltaSemitones: Int) {
        update { PlaybackTuningMath.withPitch(it, PlaybackTuningMath.stepPitch(it.pitchSemitones, deltaSemitones)) }
    }

    fun reset() {
        update { PlaybackTuningMath.reset() }
    }

    private fun update(transform: (PlaybackTuningState) -> PlaybackTuningState) {
        val next = transform(_state.value)
        _state.value = next
        prefs?.edit()
            ?.putFloat(KEY_SPEED, next.speed)
            ?.putInt(KEY_PITCH, next.pitchSemitones)
            ?.apply()
        dispatchApply(next)
    }

    private fun dispatchApply(tuning: PlaybackTuningState) {
        val callback = applyCallback ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            callback(tuning)
        } else {
            mainHandler.post {
                if (applyCallback === callback) {
                    callback(tuning)
                }
            }
        }
    }

    private fun readFromPrefs(sharedPreferences: SharedPreferences): PlaybackTuningState {
        val speed = try {
            sharedPreferences.getFloat(KEY_SPEED, PlaybackTuningMath.DEFAULT_SPEED)
        } catch (_: ClassCastException) {
            PlaybackTuningMath.DEFAULT_SPEED
        }
        val pitch = try {
            sharedPreferences.getInt(KEY_PITCH, PlaybackTuningMath.DEFAULT_PITCH_SEMITONES)
        } catch (_: ClassCastException) {
            PlaybackTuningMath.DEFAULT_PITCH_SEMITONES
        }
        return PlaybackTuningState(
            speed = PlaybackTuningMath.normalizeSpeed(speed),
            pitchSemitones = PlaybackTuningMath.normalizePitch(pitch)
        )
    }
}
