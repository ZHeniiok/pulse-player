package com.pulse.player.data

import kotlinx.serialization.Serializable

@Serializable
enum class TrackSource(val label: String) {
    SPOTIFY("Spotify"),
    SOUNDCLOUD("SoundCloud"),
    YOUTUBE_MUSIC("YT Music"),
    LOCAL("Local")
}

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val source: TrackSource,
    val audioPath: String,
    val artworkPath: String? = null,
    val durationMs: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val originalUrl: String = "",
    val favoriteRevision: Long = 0L,
    val metadataRevision: Long = 0L,
    val deletedAt: Long = 0L
)

enum class DownloadState {
    QUEUED,
    RESOLVING,
    DOWNLOADING,
    COMPLETED,
    FAILED
}

data class DownloadTask(
    val id: String,
    val url: String,
    val title: String = "Getting track info…",
    val artist: String = "",
    val artworkUrl: String? = null,
    val source: TrackSource = TrackSource.YOUTUBE_MUSIC,
    val progress: Float = 0f,
    val statusText: String = "Queued",
    val state: DownloadState = DownloadState.QUEUED,
    val errorMessage: String? = null
)
