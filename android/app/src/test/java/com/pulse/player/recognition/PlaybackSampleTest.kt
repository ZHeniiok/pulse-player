package com.pulse.player.recognition

import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PlaybackSampleTest {
    private val blank = ShortArray(PlaybackSample.BLOCK)
    private val signal = ShortArray(PlaybackSample.BLOCK) { if (it % 2 == 0) 700 else -700 }

    @Test fun silentOrNearlySilentInputIsNeverUploaded() {
        val sample = PlaybackSample()
        repeat(1500) { sample.append(blank, blank.size) }
        assertFalse(sample.full)
        assertTrue(sample.clips().isEmpty())
        repeat(4) { sample.append(signal, signal.size) }
        repeat(600) { sample.append(blank, blank.size) }
        assertTrue(sample.clips().isEmpty())
    }

    @Test fun ignoresInitialSilenceAndKeepsPausesInAudio() {
        val sample = PlaybackSample()
        repeat(200) { sample.append(blank, blank.size) }
        repeat(100) { sample.append(signal, signal.size) }
        repeat(20) { sample.append(blank, blank.size) }
        repeat(100) { sample.append(signal, signal.size) }
        val raw = sample.clips().single()
        val wav = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(44 + 220 * PlaybackSample.BLOCK * 2, raw.size)
        assertEquals("RIFF", String(raw, 0, 4))
        assertEquals(raw.size - 8, wav.getInt(4))
        assertEquals("WAVEfmt ", String(raw, 8, 8))
        assertEquals(2, wav.getShort(22).toInt())
        assertEquals(44100, wav.getInt(24))
        assertEquals(16, wav.getShort(34).toInt())
        assertEquals(raw.size - 44, wav.getInt(40))
        assertEquals(700, wav.getShort(44).toInt())
        assertEquals(0, wav.getShort(44 + 110 * PlaybackSample.BLOCK * 2).toInt())
    }

    @Test fun capsAudioAtTwelveSeconds() {
        val sample = PlaybackSample()
        repeat(850) { sample.append(signal, signal.size) }
        assertTrue(sample.full)
        val clips = sample.clips(doubleCheck = true)
        assertEquals(2, clips.size)
        assertEquals(44100 * 2 * 2 * 12, clips.sumOf { it.size - 44 })
    }

    @Test fun postsWavFileWithoutUrlOrCaption() {
        val sample = PlaybackSample()
        repeat(200) { sample.append(signal, signal.size) }
        val buf = Buffer()
        val request = AudD().request(sample.clips().single(), "")
        request.body!!.writeTo(buf)
        val form = buf.readUtf8()
        assertTrue(form.contains("name=\"file\"; filename=\"sample.wav\""))
        assertTrue(form.contains("audio/wav"))
        assertTrue(form.contains("RIFF"))
        assertFalse(form.contains("name=\"url\""))
        assertFalse(form.contains("tiktok.com"))
    }

    @Test fun distinguishesKeyRequirementFromInvalidAudio() {
        val body = """{"status":"error","error":{"error_code":19}}"""
        assertEquals(Recognition.KeyRequired, linkResult(parseResponse(200, body)))
    }
}
