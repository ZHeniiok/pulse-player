package com.pulse.player.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTest {

    @Test
    fun selectVariant_switchesAtWideThreshold() {
        assertEquals(WidgetLayoutVariant.COMPACT, WidgetLogic.selectVariant(140))
        assertEquals(WidgetLayoutVariant.COMPACT, WidgetLogic.selectVariant(219))
        assertEquals(WidgetLayoutVariant.WIDE, WidgetLogic.selectVariant(220))
        assertEquals(WidgetLayoutVariant.WIDE, WidgetLogic.selectVariant(320))
    }

    @Test
    fun themeFromStorage_defaultsToDark() {
        assertEquals(WidgetTheme.DARK, WidgetTheme.fromStorage(null))
        assertEquals(WidgetTheme.DARK, WidgetTheme.fromStorage(""))
        assertEquals(WidgetTheme.DARK, WidgetTheme.fromStorage("unknown"))
        assertEquals(WidgetTheme.OLED, WidgetTheme.fromStorage("OLED"))
        assertEquals(WidgetTheme.VIOLET, WidgetTheme.fromStorage("violet"))
    }

    @Test
    fun providerAndIdValidation_rejectsInvalid() {
        assertFalse(WidgetLogic.isValidWidgetId(0))
        assertFalse(WidgetLogic.isValidWidgetId(-1))
        assertTrue(WidgetLogic.isValidWidgetId(42))

        val expected = "com.pulse.player.widget.PulseWidgetProvider"
        assertTrue(WidgetLogic.isMatchingProvider(expected, expected))
        assertFalse(WidgetLogic.isMatchingProvider(null, expected))
        assertFalse(WidgetLogic.isMatchingProvider("com.other.WidgetProvider", expected))
    }

    @Test
    fun requestCode_isUniquePerWidgetAndAction() {
        val codes = mutableSetOf<Int>()
        for (id in listOf(1, 2, 10, 999)) {
            for (action in WidgetAction.entries) {
                val code = WidgetLogic.requestCode(id, action)
                assertTrue("Duplicate requestCode $code for id=$id action=$action", codes.add(code))
            }
        }
        assertNotEquals(
            WidgetLogic.requestCode(5, WidgetAction.PLAY_PAUSE),
            WidgetLogic.requestCode(5, WidgetAction.NEXT)
        )
    }

    @Test
    fun resolveDisplayState_emptyAndCoverToggle() {
        val empty = WidgetLogic.resolveDisplayState(
            title = " ",
            artist = "Artist",
            artworkUriString = "file:///tmp/art.jpg",
            hasTrack = true,
            isPlaying = true,
            config = WidgetConfig(theme = WidgetTheme.OLED, showCover = true),
            emptyTitle = "Nothing playing",
            emptySubtitle = "Tap to open Pulse Player",
            unknownArtist = "Unknown artist"
        )
        assertFalse(empty.hasTrack)
        assertFalse(empty.isPlaying)
        assertEquals("Nothing playing", empty.title)
        assertEquals("Tap to open Pulse Player", empty.artist)
        assertNull(empty.artworkUriString)
        assertEquals(WidgetTheme.OLED, empty.theme)

        val hiddenCover = WidgetLogic.resolveDisplayState(
            title = "Song",
            artist = "",
            artworkUriString = "file:///tmp/art.jpg",
            hasTrack = true,
            isPlaying = true,
            config = WidgetConfig(theme = WidgetTheme.VIOLET, showCover = false),
            emptyTitle = "Nothing playing",
            emptySubtitle = "Tap to open Pulse Player",
            unknownArtist = "Unknown artist"
        )
        assertTrue(hiddenCover.hasTrack)
        assertTrue(hiddenCover.isPlaying)
        assertEquals("Unknown artist", hiddenCover.artist)
        assertFalse(hiddenCover.showCover)
        assertNull(hiddenCover.artworkUriString)
        assertEquals(WidgetTheme.VIOLET, hiddenCover.theme)
    }

    @Test
    fun calculateInSampleSize_boundsLargeArtwork() {
        assertEquals(1, WidgetLogic.calculateInSampleSize(256, 256, 256))
        assertEquals(4, WidgetLogic.calculateInSampleSize(1024, 1024, 256))
        assertEquals(8, WidgetLogic.calculateInSampleSize(2048, 2048, 256))
        assertEquals(1, WidgetLogic.calculateInSampleSize(0, 100, 256))

        // Panorama (wide and tall) must bound the longest side
        assertEquals(16, WidgetLogic.calculateInSampleSize(4096, 256, 256))
        assertEquals(16, WidgetLogic.calculateInSampleSize(256, 4096, 256))

        // Non-exact dimensions using ceil division
        assertEquals(2, WidgetLogic.calculateInSampleSize(257, 256, 256))
        assertEquals(8, WidgetLogic.calculateInSampleSize(1025, 512, 256))
        assertEquals(4, WidgetLogic.calculateInSampleSize(1000, 500, 256))

        // Overflow safety on extreme dimensions
        assertEquals(1 shl 30, WidgetLogic.calculateInSampleSize(Int.MAX_VALUE, Int.MAX_VALUE, 1))
        assertEquals(1 shl 30, WidgetLogic.calculateInSampleSize(Int.MAX_VALUE, 100, 1))
    }

    @Test
    fun resolveColdStartTarget_noAutoPlayOnNext() {
        assertNull(WidgetLogic.resolveColdStartTarget(0, 1200L, 0, isNextAction = false))

        val playTarget = WidgetLogic.resolveColdStartTarget(1, 5000L, 3, isNextAction = false)
        assertEquals(ColdStartTarget(targetIndex = 1, targetPositionMs = 5000L, shouldPlay = true), playTarget)

        val nextTarget = WidgetLogic.resolveColdStartTarget(1, 5000L, 3, isNextAction = true)
        assertEquals(ColdStartTarget(targetIndex = 2, targetPositionMs = 0L, shouldPlay = false), nextTarget)

        val wrapTarget = WidgetLogic.resolveColdStartTarget(2, 5000L, 3, isNextAction = true)
        assertEquals(ColdStartTarget(targetIndex = 0, targetPositionMs = 0L, shouldPlay = false), wrapTarget)
    }
}
