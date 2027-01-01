package com.pulse.player.search

import android.content.Context
import com.pulse.player.data.Track
import com.pulse.player.download.SearchResultItem
import com.pulse.player.download.TrackDownloader
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class TikTokHistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val artist: String = "",
    val recognizedAt: Long
)

object TikTokHistoryRules {
    const val MAX_ENTRIES = 50

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun append(
        existing: List<TikTokHistoryEntry>,
        title: String,
        artist: String,
        recognizedAt: Long,
        id: String = UUID.randomUUID().toString()
    ): List<TikTokHistoryEntry> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return existing.take(MAX_ENTRIES)
        val entry = TikTokHistoryEntry(
            id = id,
            title = cleanTitle,
            artist = artist.trim(),
            recognizedAt = recognizedAt
        )
        return (listOf(entry) + existing).take(MAX_ENTRIES)
    }

    fun filterByTitle(
        entries: List<TikTokHistoryEntry>,
        query: String
    ): List<TikTokHistoryEntry> {
        val needle = query.trim()
        if (needle.isEmpty()) return entries
        return entries.filter { it.title.contains(needle, ignoreCase = true) }
    }

    fun encode(entries: List<TikTokHistoryEntry>): String =
        json.encodeToString(entries.take(MAX_ENTRIES))

    fun decode(raw: String?): List<TikTokHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<TikTokHistoryEntry>>(raw)
                .filter { it.title.isNotBlank() }
                .take(MAX_ENTRIES)
        }.getOrDefault(emptyList())
    }
}

class TikTokHistoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<TikTokHistoryEntry> =
        TikTokHistoryRules.decode(prefs.getString(KEY_HISTORY, null))

    fun save(entries: List<TikTokHistoryEntry>) {
        val trimmed = entries.take(TikTokHistoryRules.MAX_ENTRIES)
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_HISTORY).apply()
        } else {
            prefs.edit().putString(KEY_HISTORY, TikTokHistoryRules.encode(trimmed)).apply()
        }
    }

    fun clear() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    private companion object {
        const val PREFS_NAME = "pulse_tiktok_history_prefs"
        const val KEY_HISTORY = "tiktok_recognition_history_v1"
    }
}

enum class SearchResultVariant {
    ORIGINAL,
    REMIX,
    SLOWED,
    SPED_UP
}

private val SPED_UP_REGEX = Regex(
    """(?i)(?<![\p{L}\p{N}-])(?:sped[\s-]+up|speed[\s-]+up|nightcore)(?![\p{L}\p{N}-])"""
)
private val SLOWED_REGEX = Regex(
    """(?i)(?<![\p{L}\p{N}-])(?:(?:super|ultra)\s+)?slowed(?:\s*(?:\+|&|and)\s*reverb|[\s-]+reverb)?(?![\p{L}\p{N}-])"""
)
private val REMIX_REGEX = Regex(
    """(?i)(?<![\p{L}\p{N}-])(?<!non[-\s])(?<!not\s)(?<!no\s)(?:remix(?:ed)?|rmx|bootleg|rework|mash[\s-]?up)(?![\p{L}\p{N}-])"""
)

fun classifySearchResultVariant(title: String): SearchResultVariant {
    val clean = title.trim()
    if (clean.isEmpty()) return SearchResultVariant.ORIGINAL
    return when {
        SPED_UP_REGEX.containsMatchIn(clean) -> SearchResultVariant.SPED_UP
        SLOWED_REGEX.containsMatchIn(clean) -> SearchResultVariant.SLOWED
        REMIX_REGEX.containsMatchIn(clean) -> SearchResultVariant.REMIX
        else -> SearchResultVariant.ORIGINAL
    }
}

fun matchLocalTrackForPreview(
    item: SearchResultItem,
    tracks: List<Track>
): Track? {
    val activeTracks = tracks.filter { it.deletedAt <= 0 && it.audioPath.isNotBlank() }
    if (activeTracks.isEmpty()) return null

    val itemUrl = TrackDownloader.normalizeUrl(item.url)
    if (itemUrl.isNotBlank()) {
        activeTracks.firstOrNull { track ->
            val trackUrl = TrackDownloader.normalizeUrl(track.originalUrl)
            trackUrl.isNotBlank() && trackUrl == itemUrl
        }?.let { return it }
    }

    val itemTitle = item.title.trim()
    val itemArtist = item.artist.trim()
    if (itemTitle.isNotEmpty() && itemArtist.isNotEmpty()) {
        return activeTracks.firstOrNull { track ->
            track.title.trim().equals(itemTitle, ignoreCase = true) &&
                track.artist.trim().equals(itemArtist, ignoreCase = true)
        }
    }

    return null
}

enum class PreviewStopReason {
    USER_STOP,
    ENDED,
    SWITCH,
    AUDIO_FOCUS_LOSS,
    LIFECYCLE_STOP,
    MAIN_TAKEOVER,
    ERROR,
    CLEARED
}

class PreviewResumeTracker {
    var shouldResumeMain: Boolean = false
        private set

    fun onStart(isSwitchingPreview: Boolean, mainWasPlaying: Boolean) {
        if (!isSwitchingPreview) {
            shouldResumeMain = mainWasPlaying
        }
    }

    fun onStop(reason: PreviewStopReason): Boolean {
        if (reason == PreviewStopReason.SWITCH) {
            return false
        }
        val resume = shouldResumeMain && when (reason) {
            PreviewStopReason.USER_STOP,
            PreviewStopReason.ENDED,
            PreviewStopReason.CLEARED -> true
            PreviewStopReason.AUDIO_FOCUS_LOSS,
            PreviewStopReason.LIFECYCLE_STOP,
            PreviewStopReason.MAIN_TAKEOVER,
            PreviewStopReason.ERROR,
            PreviewStopReason.SWITCH -> false
        }
        shouldResumeMain = false
        return resume
    }
}
