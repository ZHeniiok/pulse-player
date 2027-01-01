package com.pulse.player.data

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

sealed interface UpdateTrackResult {
    data class Updated(val track: Track) : UpdateTrackResult
    data object NotFound : UpdateTrackResult
    data object Deleted : UpdateTrackResult
    data object Stale : UpdateTrackResult
}

class TrackRepository internal constructor(
    private val filesDirProvider: () -> File,
    private val externalMusicDirProvider: () -> File?,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    fileSyncer: (File) -> Unit = TrackStorage::syncFile
) {
    constructor(context: Context) : this(
        filesDirProvider = { context.filesDir },
        externalMusicDirProvider = { context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) }
    )

    constructor(
        filesDir: File,
        externalMusicDir: File? = null,
        nowMillis: () -> Long = { System.currentTimeMillis() },
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        fileSyncer: (File) -> Unit = TrackStorage::syncFile
    ) : this(
        filesDirProvider = { filesDir },
        externalMusicDirProvider = { externalMusicDir },
        nowMillis = nowMillis,
        ioDispatcher = ioDispatcher,
        fileSyncer = fileSyncer
    )

    private val baseFilesDir: File = filesDirProvider()

    private val storage = TrackStorage(
        filesDir = baseFilesDir,
        fileSyncer = fileSyncer
    )

    private val processLock: Any = TrackStorage.lockForDir(baseFilesDir)
    private val mutex: Mutex = mutexForDir(baseFilesDir)

    val audioDir: File
        get() = synchronized(processLock) {
            val base = externalMusicDirProvider() ?: filesDirProvider()
            File(base, "PulseTracks").apply { mkdirs() }
        }

    val artworkDir: File
        get() = synchronized(processLock) {
            File(filesDirProvider(), "artworks").apply { mkdirs() }
        }

    private val _allTracks = MutableStateFlow<List<Track>>(emptyList())
    val allTracks: StateFlow<List<Track>> = _allTracks.asStateFlow()

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _storageError = MutableStateFlow<Throwable?>(null)
    val storageError: StateFlow<Throwable?> = _storageError.asStateFlow()

    init {
        loadTracksSync()
    }

    private fun publishState(all: List<Track>) {
        val sortedAll = TrackStorage.sortTracks(all)
        _allTracks.value = sortedAll
        _tracks.value = sortedAll.filter { it.deletedAt == 0L }
    }

    private fun loadTracksSync() = synchronized(processLock) {
        try {
            val outcome = storage.loadInitialWithStatus()
            publishState(outcome.tracks)
            _storageError.value = outcome.warning
        } catch (e: Throwable) {
            _storageError.value = e
            _allTracks.value = emptyList()
            _tracks.value = emptyList()
        }
    }

    private suspend fun <R> mutateSerialized(
        block: (current: List<Track>) -> Pair<List<Track>?, R>
    ): R = withContext(ioDispatcher) {
        mutex.withLock {
            synchronized(processLock) {
                try {
                    val (updated, result) = storage.update(block)
                    publishState(updated)
                    _storageError.value = null
                    result
                } catch (e: Throwable) {
                    _storageError.value = e
                    throw e
                }
            }
        }
    }

    suspend fun addTrack(track: Track): Unit = mutateSerialized { current ->
        require(track.id.isNotBlank()) { "Track id must not be blank" }
        if (current.any { it.id == track.id }) {
            throw IllegalArgumentException("Track with id '${track.id}' already exists")
        }
        val updated = listOf(track) + current
        updated to Unit
    }

    suspend fun toggleFavorite(trackId: String): Unit = mutateSerialized { current ->
        var changed = false
        val updated = current.map { track ->
            if (track.id == trackId) {
                changed = true
                track.copy(
                    isFavorite = !track.isFavorite,
                    favoriteRevision = track.favoriteRevision + 1L
                )
            } else {
                track
            }
        }
        (if (changed) updated else null) to Unit
    }

    suspend fun deleteTrack(trackId: String): Unit = mutateSerialized { current ->
        var changed = false
        val deletedTimestamp = nowMillis().coerceAtLeast(1L)
        val updated = current.map { track ->
            if (track.id == trackId && track.deletedAt == 0L) {
                changed = true
                track.copy(deletedAt = deletedTimestamp)
            } else {
                track
            }
        }
        (if (changed) updated else null) to Unit
    }

    suspend fun restoreTrack(trackId: String): Unit = mutateSerialized { current ->
        var changed = false
        val updated = current.map { track ->
            if (track.id == trackId && track.deletedAt != 0L) {
                changed = true
                track.copy(deletedAt = 0L)
            } else {
                track
            }
        }
        (if (changed) updated else null) to Unit
    }

    suspend fun updateTrackMetadata(
        expected: Track,
        title: String,
        artist: String,
        artworkPath: String? = expected.artworkPath
    ): UpdateTrackResult = mutateSerialized { current ->
        val trimmedTitle = title.trim()
        require(trimmedTitle.isNotBlank()) { "Track title must not be blank" }
        val trimmedArtist = artist.trim()

        val existing = current.firstOrNull { it.id == expected.id }
            ?: return@mutateSerialized null to UpdateTrackResult.NotFound

        if (existing.deletedAt != 0L) {
            return@mutateSerialized null to UpdateTrackResult.Deleted
        }

        if (existing.title != expected.title ||
            existing.artist != expected.artist ||
            existing.artworkPath != expected.artworkPath ||
            existing.metadataRevision != expected.metadataRevision ||
            existing.deletedAt != expected.deletedAt
        ) {
            return@mutateSerialized null to UpdateTrackResult.Stale
        }

        val textChanged = trimmedTitle != existing.title || trimmedArtist != existing.artist
        val artworkChanged = artworkPath != existing.artworkPath
        if (!textChanged && !artworkChanged) {
            return@mutateSerialized null to UpdateTrackResult.Updated(existing)
        }

        val updatedTrack = existing.copy(
            title = trimmedTitle,
            artist = trimmedArtist,
            artworkPath = artworkPath,
            metadataRevision = if (textChanged) existing.metadataRevision + 1L else existing.metadataRevision
        )
        val updatedList = current.map { if (it.id == existing.id) updatedTrack else it }
        updatedList to UpdateTrackResult.Updated(updatedTrack)
    }

    suspend fun mergeSynced(expected: Track, merged: Track): Boolean = mutateSerialized { current ->
        require(expected.id == merged.id) {
            "Expected track id '${expected.id}' does not match merged track id '${merged.id}'"
        }
        val existing = current.firstOrNull { it.id == expected.id }
            ?: return@mutateSerialized null to false

        if (existing != expected) {
            return@mutateSerialized null to false
        }

        val sanitized = merged.copy(
            id = existing.id,
            audioPath = existing.audioPath,
            artworkPath = existing.artworkPath,
            deletedAt = existing.deletedAt
        )
        if (sanitized == existing) {
            return@mutateSerialized null to true
        }

        val updated = current.map { if (it.id == existing.id) sanitized else it }
        updated to true
    }

    fun getTotalStorageBytes(): Long = synchronized(processLock) {
        val audioBytes = audioDir.listFiles()?.sumOf { it.length() } ?: 0L
        val artBytes = artworkDir.listFiles()?.sumOf { it.length() } ?: 0L
        audioBytes + artBytes
    }

    companion object {
        private val dirMutexes = ConcurrentHashMap<String, Mutex>()

        private fun mutexForDir(dir: File): Mutex {
            val key = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
            return dirMutexes.computeIfAbsent(key) { Mutex() }
        }
    }
}
