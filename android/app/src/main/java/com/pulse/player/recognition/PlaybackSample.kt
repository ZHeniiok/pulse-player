package com.pulse.player.recognition

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Bounded stereo PCM capture. Discard initial silence while switching back to TikTok. */
internal class PlaybackSample {
    companion object {
        const val RATE = 44100
        const val CHANNELS = 2
        const val BLOCK = RATE * CHANNELS / 50 // 20 ms
        const val MAX_SAMPLES = RATE * CHANNELS * 12
        private const val HEADER = 44
    }

    private val audio = ByteBuffer.allocate(HEADER + MAX_SAMPLES * 2).order(ByteOrder.LITTLE_ENDIAN)
    private var audibleSamples = 0
    val full get() = !audio.hasRemaining()

    init {
        audio.position(HEADER)
    }

    fun append(chunk: ShortArray, count: Int) {
        val length = minOf(count, audio.remaining() / 2)
        var peak = 0
        for (i in 0 until length) peak = maxOf(peak, abs(chunk[i].toInt()))
        if (peak >= 100) audibleSamples += length
        if (audibleSamples == 0) return
        for (i in 0 until length) audio.putShort(chunk[i])
    }

    fun wav(): ByteArray? {
        if (audibleSamples < RATE * CHANNELS * 3) return null
        val size = audio.position()
        val data = size - HEADER
        audio.rewind()
        audio.put("RIFF".toByteArray()).putInt(size - 8).put("WAVEfmt ".toByteArray())
        audio.putInt(16).putShort(1).putShort(CHANNELS.toShort())
        audio.putInt(RATE).putInt(RATE * CHANNELS * 2)
        audio.putShort((CHANNELS * 2).toShort()).putShort(16)
        audio.put("data".toByteArray()).putInt(data)
        return if (size == audio.capacity()) audio.array() else audio.array().copyOf(size)
    }
}
