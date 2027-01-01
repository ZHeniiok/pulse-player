package com.pulse.player.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class PlaybackTuningTest {

    @Test
    fun defaultsAndReset() {
        val state = PlaybackTuningMath.reset()
        assertEquals(1.0f, state.speed, 0.0001f)
        assertEquals(0, state.pitchSemitones)
        assertEquals(1.0f, state.pitchRatio, 0.0001f)
        assertTrue(state.isDefault)

        val modified = PlaybackTuningMath.withPitch(
            PlaybackTuningMath.withSpeed(state, 1.5f),
            3
        )
        assertFalse(modified.isDefault)

        val reset = PlaybackTuningMath.reset()
        assertEquals(1.0f, reset.speed, 0.0001f)
        assertEquals(0, reset.pitchSemitones)
        assertTrue(reset.isDefault)
    }

    @Test
    fun speedClampsAndSnapsToStep() {
        assertEquals(0.50f, PlaybackTuningMath.normalizeSpeed(0.10f), 0.0001f)
        assertEquals(0.50f, PlaybackTuningMath.normalizeSpeed(0.50f), 0.0001f)
        assertEquals(2.00f, PlaybackTuningMath.normalizeSpeed(2.00f), 0.0001f)
        assertEquals(2.00f, PlaybackTuningMath.normalizeSpeed(3.50f), 0.0001f)

        assertEquals(1.00f, PlaybackTuningMath.normalizeSpeed(1.024f), 0.0001f)
        assertEquals(1.05f, PlaybackTuningMath.normalizeSpeed(1.026f), 0.0001f)
        assertEquals(1.15f, PlaybackTuningMath.normalizeSpeed(1.13f), 0.0001f)
        assertEquals(0.75f, PlaybackTuningMath.normalizeSpeed(0.76f), 0.0001f)
    }

    @Test
    fun invalidValuesFallBackToDefaults() {
        assertEquals(1.00f, PlaybackTuningMath.normalizeSpeed(Float.NaN), 0.0001f)
        assertEquals(1.00f, PlaybackTuningMath.normalizeSpeed(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(1.00f, PlaybackTuningMath.normalizeSpeed(Float.NEGATIVE_INFINITY), 0.0001f)

        assertEquals(0, PlaybackTuningMath.normalizePitchFromFloat(Float.NaN))
        assertEquals(0, PlaybackTuningMath.normalizePitchFromFloat(Float.POSITIVE_INFINITY))
        assertEquals(0, PlaybackTuningMath.normalizePitchFromFloat(Float.NEGATIVE_INFINITY))
    }

    @Test
    fun pitchClampsAndSemitoneMath() {
        assertEquals(-12, PlaybackTuningMath.normalizePitch(-24))
        assertEquals(12, PlaybackTuningMath.normalizePitch(24))
        assertEquals(-12, PlaybackTuningMath.normalizePitchFromFloat(-15.7f))
        assertEquals(12, PlaybackTuningMath.normalizePitchFromFloat(13.2f))

        assertEquals(0.5f, PlaybackTuningMath.pitchSemitonesToRatio(-12), 0.0001f)
        assertEquals(1.0f, PlaybackTuningMath.pitchSemitonesToRatio(0), 0.0001f)
        assertEquals(2.0f, PlaybackTuningMath.pitchSemitonesToRatio(12), 0.0001f)
        assertEquals(2.0.pow(7.0 / 12.0).toFloat(), PlaybackTuningMath.pitchSemitonesToRatio(7), 0.0001f)
        assertEquals(2.0.pow(-5.0 / 12.0).toFloat(), PlaybackTuningMath.pitchSemitonesToRatio(-5), 0.0001f)
    }

    @Test
    fun independentUpdatesAndSteps() {
        val base = PlaybackTuningState(speed = 1.0f, pitchSemitones = 0)
        val faster = PlaybackTuningMath.withSpeed(base, 1.35f)
        assertEquals(1.35f, faster.speed, 0.0001f)
        assertEquals(0, faster.pitchSemitones)

        val higher = PlaybackTuningMath.withPitch(faster, 4)
        assertEquals(1.35f, higher.speed, 0.0001f)
        assertEquals(4, higher.pitchSemitones)

        assertEquals(1.40f, PlaybackTuningMath.stepSpeed(higher.speed, 1), 0.0001f)
        assertEquals(0.50f, PlaybackTuningMath.stepSpeed(0.50f, -1), 0.0001f)
        assertEquals(2.00f, PlaybackTuningMath.stepSpeed(2.00f, 1), 0.0001f)

        assertEquals(3, PlaybackTuningMath.stepPitch(higher.pitchSemitones, -1))
        assertEquals(-12, PlaybackTuningMath.stepPitch(-12, -1))
        assertEquals(12, PlaybackTuningMath.stepPitch(12, 1))
    }

    @Test
    fun lyricDelayDividesBySpeedBeforeClamp() {
        assertEquals(60L, PlaybackTuningMath.lyricDelayMs(null, 1000L, 0, 2.0f))
        assertEquals(20L, PlaybackTuningMath.lyricDelayMs(1040L, 1000L, 0, 2.0f))
        assertEquals(40L, PlaybackTuningMath.lyricDelayMs(1020L, 1000L, 0, 0.5f))
        assertEquals(8L, PlaybackTuningMath.lyricDelayMs(1010L, 1000L, 0, 2.0f))
        assertEquals(8L, PlaybackTuningMath.lyricDelayMs(900L, 1000L, 0, 1.0f))
        assertEquals(60L, PlaybackTuningMath.lyricDelayMs(1500L, 1000L, 0, 2.0f))
        assertEquals(30L, PlaybackTuningMath.lyricDelayMs(1130L, 1000L, 100, 1.0f))
        assertEquals(30L, PlaybackTuningMath.lyricDelayMs(1030L, 1000L, 0, Float.NaN))
    }
}
