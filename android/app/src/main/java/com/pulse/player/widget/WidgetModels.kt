package com.pulse.player.widget

enum class WidgetTheme(val storageKey: String) {
    DARK("dark"),
    OLED("oled"),
    VIOLET("violet");

    companion object {
        fun fromStorage(raw: String?): WidgetTheme {
            val normalized = raw?.trim()?.lowercase() ?: return DARK
            return entries.firstOrNull { it.storageKey == normalized } ?: DARK
        }
    }
}

enum class WidgetLayoutVariant {
    COMPACT,
    WIDE
}

enum class WidgetAction(val actionString: String, val codeOffset: Int) {
    PLAY_PAUSE("com.pulse.player.widget.ACTION_PLAY_PAUSE", 1),
    NEXT("com.pulse.player.widget.ACTION_NEXT", 2),
    OPEN_APP("com.pulse.player.widget.ACTION_OPEN_APP", 3),
    CONFIGURE("com.pulse.player.widget.ACTION_CONFIGURE", 4);

    companion object {
        fun fromActionString(action: String?): WidgetAction? {
            if (action.isNullOrBlank()) return null
            return entries.firstOrNull { it.actionString == action }
        }
    }
}

data class WidgetConfig(
    val theme: WidgetTheme = WidgetTheme.DARK,
    val showCover: Boolean = true
)

data class WidgetDisplayState(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val hasTrack: Boolean,
    val showCover: Boolean,
    val theme: WidgetTheme,
    val artworkUriString: String?
)

data class ColdStartTarget(
    val targetIndex: Int,
    val targetPositionMs: Long,
    val shouldPlay: Boolean
)

object WidgetLogic {
    const val WIDE_MIN_WIDTH_DP = 220
    const val INVALID_APPWIDGET_ID = 0
    const val MAX_WIDGET_ART_PX = 256

    fun selectVariant(minWidthDp: Int): WidgetLayoutVariant {
        return if (minWidthDp >= WIDE_MIN_WIDTH_DP) {
            WidgetLayoutVariant.WIDE
        } else {
            WidgetLayoutVariant.COMPACT
        }
    }

    fun isValidWidgetId(appWidgetId: Int): Boolean = appWidgetId > INVALID_APPWIDGET_ID

    fun isMatchingProvider(actualProviderClass: String?, expectedProviderClass: String): Boolean {
        if (actualProviderClass.isNullOrBlank() || expectedProviderClass.isBlank()) return false
        return actualProviderClass == expectedProviderClass
    }

    fun requestCode(appWidgetId: Int, action: WidgetAction): Int {
        // Deterministic unique requestCode per (appWidgetId, action) without overflow collisions
        val safeId = appWidgetId.coerceAtLeast(0)
        return (safeId * 16) + action.codeOffset
    }

    fun resolveDisplayState(
        title: String?,
        artist: String?,
        artworkUriString: String?,
        hasTrack: Boolean,
        isPlaying: Boolean,
        config: WidgetConfig,
        emptyTitle: String,
        emptySubtitle: String,
        unknownArtist: String
    ): WidgetDisplayState {
        val cleanTitle = title?.trim().orEmpty()
        val effectiveHasTrack = hasTrack && cleanTitle.isNotEmpty()
        if (!effectiveHasTrack) {
            return WidgetDisplayState(
                title = emptyTitle,
                artist = emptySubtitle,
                isPlaying = false,
                hasTrack = false,
                showCover = config.showCover,
                theme = config.theme,
                artworkUriString = null
            )
        }
        val cleanArtist = artist?.trim().orEmpty().ifEmpty { unknownArtist }
        return WidgetDisplayState(
            title = cleanTitle,
            artist = cleanArtist,
            isPlaying = isPlaying,
            hasTrack = true,
            showCover = config.showCover,
            theme = config.theme,
            artworkUriString = if (config.showCover) artworkUriString?.takeIf { it.isNotBlank() } else null
        )
    }

    fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        if (width <= 0 || height <= 0 || maxDimension <= 0) return 1
        val longest = maxOf(width.toLong(), height.toLong())
        val limit = maxDimension.toLong()
        var sampleSize = 1L
        val maxPowerOfTwo = 1L shl 30
        while (sampleSize < maxPowerOfTwo && (longest + sampleSize - 1L) / sampleSize > limit) {
            sampleSize *= 2L
        }
        return sampleSize.toInt()
    }

    fun resolveColdStartTarget(
        startIndex: Int,
        positionMs: Long,
        trackCount: Int,
        isNextAction: Boolean
    ): ColdStartTarget? {
        if (trackCount <= 0) return null
        val safeStart = startIndex.coerceIn(0, trackCount - 1)
        return if (isNextAction) {
            val nextIndex = (safeStart + 1) % trackCount
            ColdStartTarget(
                targetIndex = nextIndex,
                targetPositionMs = 0L,
                shouldPlay = false
            )
        } else {
            ColdStartTarget(
                targetIndex = safeStart,
                targetPositionMs = positionMs.coerceAtLeast(0L),
                shouldPlay = true
            )
        }
    }
}
