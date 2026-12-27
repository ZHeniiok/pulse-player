package com.pulse.player.recognition

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Use the second window even if the first one contained speech. Never retry token errors. */
internal suspend fun recognizePlayback(
    clips: List<ByteArray>,
    identify: suspend (ByteArray) -> Recognition
): Recognition {
    if (clips.isEmpty()) return Recognition.Silent
    val first = identify(clips.first())
    if (first !is Recognition.Match && first != Recognition.NoMatch) return first
    currentCoroutineContext().ensureActive()
    val second = clips.getOrNull(1)?.let { identify(it) }
    if (first is Recognition.Match && second is Recognition.Match) {
        if (key(first.title) != key(second.title) || key(first.artist) != key(second.artist)) {
            return Recognition.Conflict
        }
        if (first.artist.isNotBlank()) return first
    }
    val candidate = first as? Recognition.Match ?: second as? Recognition.Match
    return candidate?.copy(tentative = true) ?: second ?: first
}

// Keep version labels such as "remix" and "slowed" significant.
private fun key(text: String) = text.trim().lowercase().replace(Regex("\\s+"), " ")
