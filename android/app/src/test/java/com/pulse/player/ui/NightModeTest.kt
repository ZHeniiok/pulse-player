package com.pulse.player.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NightModeTest {

    @Test
    fun openNightStartsWithoutLyricsLoading() {
        val surface = NightModeNavigation.openNight()
        assertEquals(NowPlayingSurface.NIGHT, surface)
        assertTrue(NightModeNavigation.isNight(surface))
        assertFalse(NightModeNavigation.shouldLoadLyrics(surface))
    }

    @Test
    fun toggleNightLyricsSwitchesBetweenTitleAndLyrics() {
        val withLyrics = NightModeNavigation.toggleNightLyrics(NowPlayingSurface.NIGHT)
        assertEquals(NowPlayingSurface.NIGHT_LYRICS, withLyrics)
        assertTrue(NightModeNavigation.isNight(withLyrics))
        assertTrue(NightModeNavigation.shouldLoadLyrics(withLyrics))

        val backToTitle = NightModeNavigation.toggleNightLyrics(withLyrics)
        assertEquals(NowPlayingSurface.NIGHT, backToTitle)
        assertFalse(NightModeNavigation.shouldLoadLyrics(backToTitle))
    }

    @Test
    fun backAndExitReturnToRegularPlayer() {
        assertEquals(NowPlayingSurface.REGULAR, NightModeNavigation.handleBack(NowPlayingSurface.NIGHT))
        assertEquals(NowPlayingSurface.REGULAR, NightModeNavigation.handleBack(NowPlayingSurface.NIGHT_LYRICS))
        assertEquals(NowPlayingSurface.REGULAR, NightModeNavigation.handleBack(NowPlayingSurface.LYRICS))
        assertNull(NightModeNavigation.handleBack(NowPlayingSurface.REGULAR))

        assertEquals(NowPlayingSurface.REGULAR, NightModeNavigation.exitNight())
        assertFalse(NightModeNavigation.shouldLoadLyrics(NowPlayingSurface.REGULAR))
    }

    @Test
    fun contrastRatioMatchesWcagEndpoints() {
        val whiteOnBlack = NightModeContrast.contrastRatio(0xFFFFFFFF.toInt(), NightModeContrast.OLED_BLACK_RGB)
        val blackOnBlack = NightModeContrast.contrastRatio(0xFF000000.toInt(), NightModeContrast.OLED_BLACK_RGB)
        assertEquals(21.0, whiteOnBlack, 0.05)
        assertEquals(1.0, blackOnBlack, 0.01)
    }

    @Test
    fun accessibleAccentKeepsReadableColorOpaque() {
        val brightCyan = 0x7F66D9FF.toInt()
        val resolved = NightModeContrast.accessibleAccent(brightCyan)
        assertEquals(0xFF66D9FF.toInt(), resolved)
        assertTrue(NightModeContrast.contrastRatio(resolved) >= NightModeContrast.MIN_ACCENT_CONTRAST)
    }

    @Test
    fun accessibleAccentLiftsDarkHueAndFallsBackForNearBlack() {
        val darkBlue = 0xFF1F3B82.toInt()
        assertTrue(NightModeContrast.contrastRatio(darkBlue) < NightModeContrast.MIN_ACCENT_CONTRAST)
        val lifted = NightModeContrast.accessibleAccent(darkBlue)
        assertTrue(NightModeContrast.contrastRatio(lifted) >= NightModeContrast.MIN_ACCENT_CONTRAST)

        val nearBlack = 0xFF050505.toInt()
        val fallback = NightModeContrast.accessibleAccent(nearBlack)
        assertEquals(NightModeContrast.DEFAULT_FALLBACK_ACCENT_RGB, fallback)
        assertTrue(NightModeContrast.contrastRatio(fallback) >= NightModeContrast.MIN_ACCENT_CONTRAST)
    }
}
