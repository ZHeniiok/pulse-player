package com.pulse.player.recognition

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Fixed 20 ms frames, even when AudioRecord returns a partial read. */
internal class PlaybackSample {
    companion object {
        const val RATE = 44100
        const val CHANNELS = 2
        private const val FPS = 50
        const val BLOCK = RATE * CHANNELS / FPS
        private const val MIN_SOUND = 3 * FPS
        private const val HEADER = 44
    }

    private val audible = BooleanArray(12 * FPS)
    private val pcm = ShortArray(audible.size * BLOCK)
    private var frames = 0
    private var partial = 0
    private var end = 0
    private var sound = 0
    val full get() = frames == audible.size || (sound >= MIN_SOUND && frames - end >= 2 * FPS)

    fun append(chunk: ShortArray, count: Int) {
        var offset = 0
        while (offset < count && !full) {
            val start = frames * BLOCK
            val n = minOf(count - offset, BLOCK - partial)
            chunk.copyInto(pcm, start + partial, offset, offset + n)
            partial += n
            offset += n
            if (partial < BLOCK) return
            partial = 0
            // Average level keeps an isolated click from starting a twelve-second capture.
            var level = 0
            for (i in start until start + BLOCK) level += abs(pcm[i].toInt())
            val active = level >= BLOCK * 40
            if (active) {
                end = frames + 1
                sound++
            } else if (frames == 0) continue
            audible[frames++] = active
            if (sound < MIN_SOUND && frames - end >= FPS) {
                // Ignore a brief sound before playback resumes. Never splice across a long gap.
                frames = 0
                end = 0
                sound = 0
            }
        }
    }

    fun clips(doubleCheck: Boolean = false): List<ByteArray> {
        if (sound < MIN_SOUND) return emptyList()
        // Keep short clips intact. Only compare independent windows with enough signal in each.
        val middle = end / 2
        if (doubleCheck && end >= 10 * FPS) {
            val first = (0 until middle).count { audible[it] }
            if (minOf(first, sound - first) >= 4 * FPS) {
                return listOf(wav(0, middle), wav(middle, end))
            }
        }
        return listOf(wav(0, end))
    }

    private fun wav(from: Int, until: Int): ByteArray {
        val length = (until - from) * BLOCK
        val data = length * 2
        val audio = ByteBuffer.allocate(HEADER + data).order(ByteOrder.LITTLE_ENDIAN)
        audio.put("RIFF".toByteArray()).putInt(HEADER + data - 8).put("WAVEfmt ".toByteArray())
        audio.putInt(16).putShort(1).putShort(CHANNELS.toShort())
        audio.putInt(RATE).putInt(RATE * CHANNELS * 2)
        audio.putShort((CHANNELS * 2).toShort()).putShort(16)
        audio.put("data".toByteArray()).putInt(data)
        audio.asShortBuffer().put(pcm, from * BLOCK, length)
        return audio.array()
    }
}
