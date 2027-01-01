package com.pulse.player.player

import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

data class PlaybackTuningState(
    val speed: Float = PlaybackTuningMath.DEFAULT_SPEED,
    val pitchSemitones: Int = PlaybackTuningMath.DEFAULT_PITCH_SEMITONES
) {
    val pitchRatio: Float
        get() = PlaybackTuningMath.pitchSemitonesToRatio(pitchSemitones)

    val isDefault: Boolean
        get() = speed == PlaybackTuningMath.DEFAULT_SPEED &&
            pitchSemitones == PlaybackTuningMath.DEFAULT_PITCH_SEMITONES

    fun formatSpeed(): String {
        val normalized = PlaybackTuningMath.normalizeSpeed(speed)
        val formatted = String.format(Locale.US, "%.2f", normalized)
            .trimEnd('0')
            .trimEnd('.')
        return "${formatted}x"
    }

    fun formatPitch(unit: String = "st"): String {
        val normalized = PlaybackTuningMath.normalizePitch(pitchSemitones)
        val prefix = if (normalized > 0) "+" else ""
        return "$prefix$normalized $unit"
    }
}

object PlaybackTuningMath {
    const val MIN_SPEED = 0.50f
    const val MAX_SPEED = 2.00f
    const val SPEED_STEP = 0.05f
    const val DEFAULT_SPEED = 1.00f

    const val MIN_PITCH_SEMITONES = -12
    const val MAX_PITCH_SEMITONES = 12
    const val DEFAULT_PITCH_SEMITONES = 0

    const val LYRIC_MIN_DELAY_MS = 8L
    const val LYRIC_MAX_DELAY_MS = 60L

    fun normalizeSpeed(value: Float): Float {
        if (!value.isFinite()) return DEFAULT_SPEED
        val clamped = value.coerceIn(MIN_SPEED, MAX_SPEED)
        val stepIndex = (clamped / SPEED_STEP).roundToInt()
        val snapped = (stepIndex * 5) / 100f
        return snapped.coerceIn(MIN_SPEED, MAX_SPEED)
    }

    fun normalizePitch(semitones: Int): Int {
        return semitones.coerceIn(MIN_PITCH_SEMITONES, MAX_PITCH_SEMITONES)
    }

    fun normalizePitchFromFloat(value: Float): Int {
        if (!value.isFinite()) return DEFAULT_PITCH_SEMITONES
        return value.roundToInt().coerceIn(MIN_PITCH_SEMITONES, MAX_PITCH_SEMITONES)
    }

    fun pitchSemitonesToRatio(semitones: Int): Float {
        val clamped = normalizePitch(semitones)
        return 2.0.pow(clamped.toDouble() / 12.0).toFloat()
    }

    fun stepSpeed(current: Float, deltaSteps: Int): Float {
        val currentStep = (normalizeSpeed(current) / SPEED_STEP).roundToInt()
        val targetStep = currentStep + deltaSteps
        return normalizeSpeed((targetStep * 5) / 100f)
    }

    fun stepPitch(current: Int, deltaSemitones: Int): Int {
        return normalizePitch(normalizePitch(current) + deltaSemitones)
    }

    fun withSpeed(current: PlaybackTuningState, speed: Float): PlaybackTuningState {
        return current.copy(speed = normalizeSpeed(speed))
    }

    fun withPitch(current: PlaybackTuningState, semitones: Int): PlaybackTuningState {
        return current.copy(pitchSemitones = normalizePitch(semitones))
    }

    fun reset(): PlaybackTuningState {
        return PlaybackTuningState(DEFAULT_SPEED, DEFAULT_PITCH_SEMITONES)
    }

    /**
     * Computes real-time coroutine delay until the next lyric line.
     * [positionMs] and [nextLineTimeMs] remain on the unscaled media clock,
     * while the remaining media delta is divided by playback [speed] before clamping.
     */
    fun lyricDelayMs(
        nextLineTimeMs: Long?,
        positionMs: Long,
        advanceMs: Int,
        speed: Float
    ): Long {
        if (nextLineTimeMs == null) return LYRIC_MAX_DELAY_MS
        val effectiveSpeed = normalizeSpeed(speed)
        val remainingMediaMs = (nextLineTimeMs - positionMs - advanceMs).toDouble()
        val scaledDelayMs = (remainingMediaMs / effectiveSpeed.toDouble()).toLong()
        return scaledDelayMs.coerceIn(LYRIC_MIN_DELAY_MS, LYRIC_MAX_DELAY_MS)
    }
}
