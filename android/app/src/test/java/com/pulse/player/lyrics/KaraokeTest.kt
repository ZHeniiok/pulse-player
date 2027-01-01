package com.pulse.player.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KaraokeTest {

    @Test
    fun parsesEnhancedLrcWithTerminalTagAndExactOffsets() {
        val lrc = "[00:01.00]<00:01.00>Alpha <00:01.50>beta <00:02.10>gamma<00:02.60>"
        val lyrics = parseLines(lrc)

        assertTrue(lyrics.timed)
        assertEquals(1, lyrics.lines.size)
        val verse = lyrics.lines[0]
        assertEquals(1000L, verse.time)
        assertEquals("Alpha beta gamma", verse.text)
        assertEquals(3, verse.words.size)

        assertEquals(TimedWord(1000L, 1500L, 0, 5), verse.words[0])
        assertEquals("Alpha", verse.text.substring(verse.words[0].start, verse.words[0].end))

        assertEquals(TimedWord(1500L, 2100L, 6, 10), verse.words[1])
        assertEquals("beta", verse.text.substring(verse.words[1].start, verse.words[1].end))

        assertEquals(TimedWord(2100L, 2600L, 11, 16), verse.words[2])
        assertEquals("gamma", verse.text.substring(verse.words[2].start, verse.words[2].end))
    }

    @Test
    fun parsesEnhancedLrcWithoutTerminalTagUsesNextLineBoundary() {
        val lrc = """
            [00:01.00]<00:01.00>First <00:01.60>line
            [00:03.00]<00:03.00>Second<00:03.50>
        """.trimIndent()
        val lyrics = parseLines(lrc)

        assertEquals(2, lyrics.lines.size)
        val first = lyrics.lines[0]
        assertEquals(2, first.words.size)
        assertEquals(TimedWord(1000L, 1600L, 0, 5), first.words[0])
        assertEquals(TimedWord(1600L, 3000L, 6, 10), first.words[1])
        assertEquals("line", first.text.substring(first.words[1].start, first.words[1].end))

        val second = lyrics.lines[1]
        assertEquals(1, second.words.size)
        assertEquals(TimedWord(3000L, 3500L, 0, 6), second.words[0])
    }

    @Test
    fun preservesSpacesPunctuationAndUnicodeOffsets() {
        val lrc = "[00:02.00]<00:02.00>Привіт,  <00:02.40>café! <00:02.80>世界<00:03.20>"
        val lyrics = parseLines(lrc)
        val verse = lyrics.lines.single()

        assertEquals("Привіт,  café! 世界", verse.text)
        assertEquals(3, verse.words.size)
        assertEquals("Привіт,", verse.text.substring(verse.words[0].start, verse.words[0].end))
        assertEquals("café!", verse.text.substring(verse.words[1].start, verse.words[1].end))
        assertEquals("世界", verse.text.substring(verse.words[2].start, verse.words[2].end))
    }

    @Test
    fun appliesLineOffsetToBothLinesAndWords() {
        val lrc = """
            [offset:500]
            [00:02.00]<00:02.00>One <00:02.50>two<00:03.00>
        """.trimIndent()
        val lyrics = parseLines(lrc)
        val verse = lyrics.lines.single()

        assertEquals(1500L, verse.time)
        assertEquals(TimedWord(1500L, 2000L, 0, 3), verse.words[0])
        assertEquals(TimedWord(2000L, 2500L, 4, 7), verse.words[1])

        val negativeOffset = parseLines("[offset:-250]\n[00:01.00]<00:01.00>Up<00:01.50>")
        val upVerse = negativeOffset.lines.single()
        assertEquals(1250L, upVerse.time)
        assertEquals(TimedWord(1250L, 1750L, 0, 2), upVerse.words[0])
    }

    @Test
    fun rejectsNonIncreasingWordMarkersToCleanLine() {
        val equal = parseLines("[00:01.00]<00:01.00>One <00:01.00>two<00:02.00>").lines.single()
        assertEquals("One two", equal.text)
        assertTrue(equal.words.isEmpty())

        val decreasing = parseLines("[00:01.00]<00:01.50>One <00:01.20>two<00:02.00>").lines.single()
        assertEquals("One two", decreasing.text)
        assertTrue(decreasing.words.isEmpty())
    }

    @Test
    fun rejectsWordMarkerPastNextLine() {
        val lrc = """
            [00:01.00]<00:01.00>One <00:02.10>two
            [00:02.00]Next
        """.trimIndent()
        val lyrics = parseLines(lrc)
        assertEquals("One two", lyrics.lines[0].text)
        assertTrue(lyrics.lines[0].words.isEmpty())

        val terminalPast = """
            [00:01.00]<00:01.00>One<00:02.50>
            [00:02.00]Next
        """.trimIndent()
        val terminalLyrics = parseLines(terminalPast)
        assertEquals("One", terminalLyrics.lines[0].text)
        assertTrue(terminalLyrics.lines[0].words.isEmpty())
    }

    @Test
    fun rejectsMalformedWordTagAndStripsCleanly() {
        val invalidSec = parseLines("[00:01.00]<00:01.00>Hello <00:60.00>world").lines.single()
        assertEquals("Hello world", invalidSec.text)
        assertTrue(invalidSec.words.isEmpty())

        val invalidFrac = parseLines("[00:01.00]<00:01.00>Hello <00:01.1234>world").lines.single()
        assertEquals("Hello world", invalidFrac.text)
        assertTrue(invalidFrac.words.isEmpty())

        val unclosed = parseLines("[00:01.00]<00:01.00>Hello <00:01.5world").lines.single()
        assertEquals("Hello", unclosed.text)
        assertTrue(unclosed.words.isEmpty())
    }

    @Test
    fun rejectsRepeatedLineTagsForWordTiming() {
        val lrc = "[00:01.00][00:05.00]<00:01.00>Hook <00:01.50>line<00:02.00>"
        val lyrics = parseLines(lrc)

        assertEquals(2, lyrics.lines.size)
        assertEquals(1000L, lyrics.lines[0].time)
        assertEquals("Hook line", lyrics.lines[0].text)
        assertTrue(lyrics.lines[0].words.isEmpty())

        assertEquals(5000L, lyrics.lines[1].time)
        assertEquals("Hook line", lyrics.lines[1].text)
        assertTrue(lyrics.lines[1].words.isEmpty())
    }

    @Test
    fun activeWordLookupAdvanceEndBoundaryAndSeekBackwards() {
        val lrc = """
            [00:01.00]<00:01.00>One<00:01.40> <00:01.50>two<00:02.00>
            [00:03.00]<00:03.00>Three<00:03.50>
        """.trimIndent()
        val lyrics = parseLines(lrc)

        // Before first word
        assertEquals(-1, lyrics.activeWord(999L))
        // First word start and inside
        assertEquals(0, lyrics.activeWord(1000L))
        assertEquals(0, lyrics.activeWord(1399L))
        // Gap between words
        assertEquals(-1, lyrics.activeWord(1400L))
        // Second word
        assertEquals(1, lyrics.activeWord(1500L))
        // Terminal end boundary
        assertEquals(-1, lyrics.activeWord(2000L))
        // Manual advance forward into word 1 and back to -1
        assertEquals(1, lyrics.activeWord(1300L, advance = 200))
        assertEquals(-1, lyrics.activeWord(1050L, advance = -100))
        // Next line word, then seek backwards to line 0 word 0
        assertEquals(0, lyrics.activeWord(3100L))
        assertEquals(0, lyrics.highlightedWord(0, 1200L, advance = 0))
        assertEquals(0, lyrics.activeWord(1200L))
    }

    @Test
    fun preservesPlainAndRegularSyncedApis() {
        val regular = parseLines("[00:01.00]Plain synced line\n[00:03.00]Second line")
        assertTrue(regular.timed)
        assertTrue(regular.lines.all { it.words.isEmpty() })
        assertEquals(0, regular.highlighted(1500L, 0))
        assertEquals(1, regular.highlighted(2800L, 300))
        assertEquals(2700L, regular.seekTime(1, 300))
        assertEquals(-1, regular.activeWord(1500L))

        val plain = parseLines("", plain = "Line A\nLine B")
        assertFalse(plain.timed)
        assertEquals(2, plain.lines.size)
        assertTrue(plain.lines.all { it.words.isEmpty() })
        assertEquals(-1, plain.active(0L))
        assertEquals(-1, plain.activeWord(0L))
    }

    @Test
    fun overrideStoreHelpersHandleBomSizeLimitHashingAndValidation() {
        val dir = File("build/tmp/lyrics_override_test")
        val idA = "../track/id:1"
        val idB = "track-2"
        val fileA = LyricsOverrideStore.fileFor(dir, idA)
        val fileB = LyricsOverrideStore.fileFor(dir, idB)

        assertEquals(dir, fileA.parentFile)
        assertTrue(fileA.name.matches(Regex("""override-[0-9a-f]{64}\.lrc""")))
        assertNotEquals(fileA.name, fileB.name)
        assertEquals(fileA, LyricsOverrideStore.fileFor(dir, idA))

        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val validBytes = bom + "[00:01.00]<00:01.00>Hi<00:01.50>".toByteArray(Charsets.UTF_8)
        val decoded = LyricsOverrideStore.normalizeLrcBytes(validBytes).getOrThrow()
        assertFalse(decoded.startsWith("\uFEFF"))
        val validated = LyricsOverrideStore.validateTimedLrc(decoded).getOrThrow()
        assertTrue(validated.timed)
        assertEquals(1, validated.lines[0].words.size)

        // Invalid UTF-8 rejected
        val badUtf8 = byteArrayOf(0xC3.toByte(), 0x28.toByte())
        assertTrue(LyricsOverrideStore.normalizeLrcBytes(badUtf8).isFailure)

        // Over 1 MiB rejected
        val oversized = ByteArray(LyricsOverrideStore.MAX_OVERRIDE_BYTES + 1) { 'a'.code.toByte() }
        assertTrue(LyricsOverrideStore.normalizeLrcBytes(oversized).isFailure)

        // Untimed / empty LRC rejected
        assertTrue(LyricsOverrideStore.validateTimedLrc("Just plain lyrics").isFailure)
        assertTrue(LyricsOverrideStore.validateTimedLrc("   ").isFailure)
    }
}
