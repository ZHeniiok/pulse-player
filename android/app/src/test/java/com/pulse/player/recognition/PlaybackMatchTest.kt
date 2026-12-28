package com.pulse.player.recognition

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PlaybackMatchTest {
    private val windows = listOf(byteArrayOf(0), byteArrayOf(1))
    private val song = Recognition.Match("Song", "Artist")
    private val candidate = song.copy(tentative = true)
    private val blank = ShortArray(PlaybackSample.BLOCK)
    private val tone = ShortArray(PlaybackSample.BLOCK) { if (it % 8 < 4) 800 else -800 }

    private fun compare(a: Recognition, b: Recognition) = runBlocking {
        recognizePlayback(windows) { if (it.first() == 0.toByte()) a else b }
    }

    @Test fun oneFullClipByDefaultAndNoSecondRequestAfterQuotaError() = runBlocking {
        val sample = PlaybackSample()
        repeat(600) { sample.append(tone, tone.size) }
        var calls = 0
        assertEquals(candidate, recognizePlayback(sample.clips()) {
            calls++
            assertEquals(44 + 600 * tone.size * 2, it.size)
            song
        })
        assertEquals(1, calls)
        assertEquals(Recognition.Quota, recognizePlayback(sample.clips(true)) { calls++; Recognition.Quota })
        assertEquals(2, calls)
    }

    @Test fun confirmsOnlyConsistentArtistAndTitle() {
        assertEquals(song, compare(song, Recognition.Match(" SONG ", "artist")))
        assertEquals(Recognition.Conflict, compare(song, song.copy(artist = "Another")))
        assertEquals(Recognition.Conflict, compare(song, song.copy(title = "Song (remix)")))
        val unknown = song.copy(artist = "")
        assertEquals(unknown.copy(tentative = true), compare(unknown, unknown))
    }

    @Test fun onlyOneResultIsAlwaysTentative() {
        assertEquals(candidate, compare(Recognition.NoMatch, song))
        assertEquals(candidate, compare(song, Recognition.NoMatch))
        assertEquals(candidate, compare(song, Recognition.Unavailable))
        assertEquals(candidate, runBlocking { recognizePlayback(windows.take(1)) { song } })
        assertEquals(Recognition.NoMatch, compare(Recognition.NoMatch, Recognition.NoMatch))
    }

    @Test fun noRequestsForSilenceAndNoRetryForErrors() = runBlocking {
        var calls = 0
        assertEquals(Recognition.Silent, recognizePlayback(emptyList()) { calls++; song })
        assertEquals(0, calls)
        assertEquals(Recognition.TokenError, recognizePlayback(windows) { calls++; Recognition.TokenError })
        assertEquals(1, calls)
    }

    @Test fun ignoresClicksAndDiscardsShortFalseStartBeforePlayback() {
        val sample = PlaybackSample()
        val click = blank.copyOf().apply { this[10] = Short.MAX_VALUE }
        repeat(700) { sample.append(click, click.size) }
        repeat(40) { sample.append(tone, tone.size) }
        repeat(100) { sample.append(blank, blank.size) }
        assertTrue(sample.clips().isEmpty())
        repeat(200) { sample.append(tone, tone.size) }
        repeat(100) { sample.append(blank, blank.size) }
        assertTrue(sample.full)
        assertEquals(44 + 200 * tone.size * 2, sample.clips().single().size)
    }

    @Test fun partialReadsProduceTwoDisjointSixSecondWindows() {
        val sample = PlaybackSample()
        repeat(600) { sample.append(tone, tone.size / 2) }
        val next = ShortArray(PlaybackSample.BLOCK) { 350 }
        repeat(300) { sample.append(next, next.size) }
        val clips = sample.clips(doubleCheck = true)
        assertEquals(2, clips.size)
        for ((i, bytes) in clips.withIndex()) {
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(300 * tone.size * 2, buffer.getInt(40))
            val data = ShortArray(300 * tone.size)
            buffer.position(44)
            buffer.asShortBuffer().get(data)
            val expected = ShortArray(data.size) { index ->
                if (i == 0) tone[index % (tone.size / 2)] else next[index % next.size]
            }
            assertArrayEquals(expected, data)
        }
    }
}
