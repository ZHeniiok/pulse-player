package com.pulse.player.data

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class TrackRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val indexFile: File
        get() = File(context.filesDir, "pulse_tracks.json")

    val audioDir: File
        get() {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
            return File(base, "PulseTracks").apply { mkdirs() }
        }

    val artworkDir: File
        get() = File(context.filesDir, "artworks").apply { mkdirs() }

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    init {
        loadTracksSync()
    }

    private fun loadTracksSync() {
        if (!indexFile.exists()) {
            _tracks.value = emptyList()
            return
        }
        runCatching {
            val raw = indexFile.readText()
            val parsed = json.decodeFromString<List<Track>>(raw)
            val valid = parsed.filter { File(it.audioPath).exists() }
                .sortedByDescending { it.addedAt }
            _tracks.value = valid
            if (valid.size != parsed.size) {
                saveTracksSync(valid)
            }
        }.onFailure {
            _tracks.value = emptyList()
        }
    }

    private fun saveTracksSync(list: List<Track>) {
        runCatching {
            indexFile.writeText(json.encodeToString(list))
        }
    }

    suspend fun addTrack(track: Track) = withContext(Dispatchers.IO) {
        val updated = listOf(track) + _tracks.value.filterNot { it.id == track.id }
        _tracks.value = updated
        saveTracksSync(updated)
    }

    suspend fun toggleFavorite(trackId: String) = withContext(Dispatchers.IO) {
        val updated = _tracks.value.map {
            if (it.id == trackId) it.copy(isFavorite = !it.isFavorite) else it
        }
        _tracks.value = updated
        saveTracksSync(updated)
    }

    suspend fun deleteTrack(trackId: String) = withContext(Dispatchers.IO) {
        val target = _tracks.value.firstOrNull { it.id == trackId }
        if (target != null) {
            runCatching { File(target.audioPath).delete() }
            target.artworkPath?.let { path -> runCatching { File(path).delete() } }
        }
        val updated = _tracks.value.filterNot { it.id == trackId }
        _tracks.value = updated
        saveTracksSync(updated)
    }

    fun getTotalStorageBytes(): Long {
        val audioBytes = audioDir.listFiles()?.sumOf { it.length() } ?: 0L
        val artBytes = artworkDir.listFiles()?.sumOf { it.length() } ?: 0L
        return audioBytes + artBytes
    }
}
