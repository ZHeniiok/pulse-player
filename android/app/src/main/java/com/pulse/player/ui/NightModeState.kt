package com.pulse.player.ui

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure navigation state for NowPlayingScreen so night mode and lyrics transitions
 * can be verified directly in JVM unit tests without Compose or Android dependencies.
 */
enum class NowPlayingSurface {
    REGULAR,
    LYRICS,
    NIGHT,
    NIGHT_LYRICS
}

object NightModeNavigation {
    fun openNight(): NowPlayingSurface = NowPlayingSurface.NIGHT

    fun toggleNightLyrics(current: NowPlayingSurface): NowPlayingSurface = when (current) {
        NowPlayingSurface.NIGHT_LYRICS -> NowPlayingSurface.NIGHT
        NowPlayingSurface.NIGHT -> NowPlayingSurface.NIGHT_LYRICS
        NowPlayingSurface.LYRICS -> NowPlayingSurface.NIGHT_LYRICS
        NowPlayingSurface.REGULAR -> NowPlayingSurface.NIGHT_LYRICS
    }

    fun exitNight(): NowPlayingSurface = NowPlayingSurface.REGULAR

    /**
     * Handles Back navigation from any NowPlaying surface.
     * Returns null only when already on REGULAR so the caller dismisses NowPlayingScreen.
     */
    fun handleBack(current: NowPlayingSurface): NowPlayingSurface? = when (current) {
        NowPlayingSurface.REGULAR -> null
        NowPlayingSurface.LYRICS,
        NowPlayingSurface.NIGHT,
        NowPlayingSurface.NIGHT_LYRICS -> NowPlayingSurface.REGULAR
    }

    fun isNight(surface: NowPlayingSurface): Boolean =
        surface == NowPlayingSurface.NIGHT || surface == NowPlayingSurface.NIGHT_LYRICS

    /**
     * Ensures no lyrics lookup/panel runs in default night mode until the user toggles lyrics.
     */
    fun shouldLoadLyrics(surface: NowPlayingSurface): Boolean =
        surface == NowPlayingSurface.LYRICS || surface == NowPlayingSurface.NIGHT_LYRICS
}

/**
 * Pure sRGB WCAG contrast helpers for OLED night mode accents.
 */
object NightModeContrast {
    const val OLED_BLACK_RGB: Int = 0xFF000000.toInt()
    const val DEFAULT_FALLBACK_ACCENT_RGB: Int = 0xFFAAB8CC.toInt()
    const val MIN_ACCENT_CONTRAST: Double = 4.5

    fun relativeLuminance(argb: Int): Double {
        val r = channelLuminance((argb shr 16) and 0xFF)
        val g = channelLuminance((argb shr 8) and 0xFF)
        val b = channelLuminance(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(foregroundArgb: Int, backgroundArgb: Int = OLED_BLACK_RGB): Double {
        val l1 = relativeLuminance(foregroundArgb)
        val l2 = relativeLuminance(backgroundArgb)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * Returns an opaque accent color with at least [minContrast] against [backgroundArgb].
     * Preserves already-accessible cover hues, gently lifts mid-dark hues toward white,
     * and falls back to [fallbackArgb] for near-black/unusable colors.
     */
    fun accessibleAccent(
        candidateArgb: Int,
        backgroundArgb: Int = OLED_BLACK_RGB,
        minContrast: Double = MIN_ACCENT_CONTRAST,
        fallbackArgb: Int = DEFAULT_FALLBACK_ACCENT_RGB
    ): Int {
        val opaqueCandidate = candidateArgb or 0xFF000000.toInt()
        if (contrastRatio(opaqueCandidate, backgroundArgb) >= minContrast) {
            return opaqueCandidate
        }

        // Near-black candidates lack meaningful hue; use the calm accessible fallback.
        if (relativeLuminance(opaqueCandidate) < 0.03) {
            return fallbackArgb or 0xFF000000.toInt()
        }

        val liftSteps = doubleArrayOf(0.35, 0.55, 0.75)
        for (fraction in liftSteps) {
            val lifted = blendTowardWhite(opaqueCandidate, fraction)
            if (contrastRatio(lifted, backgroundArgb) >= minContrast) {
                return lifted
            }
        }

        return fallbackArgb or 0xFF000000.toInt()
    }

    private fun channelLuminance(channel: Int): Double {
        val c = channel.coerceIn(0, 255) / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun blendTowardWhite(argb: Int, fraction: Double): Int {
        val r = ((argb shr 16) and 0xFF)
        val g = ((argb shr 8) and 0xFF)
        val b = (argb and 0xFF)
        val nr = (r + (255 - r) * fraction).roundToInt().coerceIn(0, 255)
        val ng = (g + (255 - g) * fraction).roundToInt().coerceIn(0, 255)
        val nb = (b + (255 - b) * fraction).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }
}
