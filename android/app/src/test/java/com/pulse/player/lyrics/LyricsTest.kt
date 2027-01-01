package com.pulse.player.lyrics

import org.junit.Assert.*
import org.junit.Test

class LyricsTest {
    @Test fun timestampsAndSeeking() {
        val l = parseLines("[offset:100]\n[00:01.20][00:04]A\n[00:02.340]B")
        assertEquals(listOf(1100L,2240L,3900L),l.lines.map { it.time })
        assertEquals(-1,l.active(1099))
        assertEquals(2,l.active(3900))
        assertEquals(0,l.active(1100))
    }
    @Test fun stripsVideoLabels() {
        assertEquals("Demo" to "Example", metadata("Example - Demo (Official Video)", "Channel"))
    }
    @Test fun plainTextDoesNotSeek() {
        assertFalse(parseLines("", "A").timed)
    }
    @Test fun rejectsOtherArtistsAndAvoidsWrongTiming() {
        val data = """[{"artistName":"AB","trackName":"X","duration":90,"syncedLyrics":"[00:02]A"}]"""
        assertTrue(selectLyrics(data,"X","AB",90000).timed)
        assertFalse(selectLyrics(data,"X","AB",145000).timed)
        assertTrue(selectLyrics(data,"X","CD",90000).lines.isEmpty())
    }

    @Test fun advanceAndSeekAgreeAtLineBoundaries() {
        val lyrics = parseLines("[00:01]A\n[00:02]B")
        for (shift in listOf(-300, 0, 100, 500)) {
            val target = lyrics.seekTime(1, shift)
            assertEquals(2000L - shift, target)
            assertEquals(0, lyrics.highlighted(target - 1, shift))
            assertEquals(1, lyrics.highlighted(target, shift))
        }
        assertEquals(0L, lyrics.seekTime(0, 1500))
        assertEquals(-1, lyrics.highlighted(0L, -300))
    }
}
