package com.pulse.player.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val RECENTLY_ADDED_PLAYLIST_ID = "__recently_added__"
const val RECENTLY_ADDED_LIMIT = 50

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val trackIds: List<String> = emptyList(),
    val coverUri: String? = null
)

object PlaylistLogic {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun encode(playlists: List<Playlist>): String {
        return json.encodeToString(playlists)
    }

    fun decode(raw: String?): List<Playlist> {
        if (raw.isNullOrBlank()) return emptyList()
        val parsed = runCatching {
            json.decodeFromString<List<Playlist>>(raw)
        }.getOrElse {
            return emptyList()
        }
        val seenIds = mutableSetOf<String>()
        return parsed.mapNotNull { item ->
            val id = item.id.trim()
            val name = item.name.trim()
            if (id.isEmpty() || name.isEmpty() || !seenIds.add(id)) {
                null
            } else {
                item.copy(
                    id = id,
                    name = name,
                    trackIds = item.trackIds.mapNotNull { it.trim().takeIf(String::isNotEmpty) }.distinct(),
                    coverUri = item.coverUri?.trim()?.takeIf(String::isNotEmpty)
                )
            }
        }
    }

    fun create(
        playlists: List<Playlist>,
        name: String,
        id: String,
        trackIds: List<String> = emptyList(),
        coverUri: String? = null
    ): List<Playlist> {
        val trimmedName = name.trim()
        val trimmedId = id.trim()
        if (trimmedName.isEmpty() || trimmedId.isEmpty()) return playlists
        if (playlists.any { it.id == trimmedId }) return playlists
        val newPlaylist = Playlist(
            id = trimmedId,
            name = trimmedName,
            trackIds = trackIds.mapNotNull { it.trim().takeIf(String::isNotEmpty) }.distinct(),
            coverUri = coverUri?.trim()?.takeIf(String::isNotEmpty)
        )
        return playlists + newPlaylist
    }

    fun rename(
        playlists: List<Playlist>,
        id: String,
        newName: String
    ): List<Playlist> {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return playlists
        return playlists.map { if (it.id == id) it.copy(name = trimmed) else it }
    }

    fun delete(
        playlists: List<Playlist>,
        id: String
    ): List<Playlist> {
        return playlists.filterNot { it.id == id }
    }

    fun setCover(
        playlists: List<Playlist>,
        id: String,
        coverUri: String?
    ): List<Playlist> {
        val normalized = coverUri?.trim()?.takeIf(String::isNotEmpty)
        return playlists.map { if (it.id == id) it.copy(coverUri = normalized) else it }
    }

    fun setTracks(
        playlists: List<Playlist>,
        id: String,
        trackIds: List<String>
    ): List<Playlist> {
        val normalized = trackIds.mapNotNull { it.trim().takeIf(String::isNotEmpty) }.distinct()
        return playlists.map { if (it.id == id) it.copy(trackIds = normalized) else it }
    }

    fun addTracks(
        playlists: List<Playlist>,
        id: String,
        trackIdsToAdd: List<String>
    ): List<Playlist> {
        val additions = trackIdsToAdd.mapNotNull { it.trim().takeIf(String::isNotEmpty) }.distinct()
        if (additions.isEmpty()) return playlists
        return playlists.map { playlist ->
            if (playlist.id == id) {
                playlist.copy(trackIds = (playlist.trackIds + additions).distinct())
            } else {
                playlist
            }
        }
    }

    fun removeTrack(
        playlists: List<Playlist>,
        id: String,
        trackId: String
    ): List<Playlist> {
        return playlists.map { playlist ->
            if (playlist.id == id) {
                playlist.copy(trackIds = playlist.trackIds.filterNot { it == trackId })
            } else {
                playlist
            }
        }
    }

    fun movePlaylist(
        playlists: List<Playlist>,
        id: String,
        direction: Int
    ): List<Playlist> {
        val index = playlists.indexOfFirst { it.id == id }
        if (index == -1 || direction == 0) return playlists
        val targetIndex = (index + if (direction < 0) -1 else 1).coerceIn(0, playlists.lastIndex)
        if (targetIndex == index) return playlists
        val mutable = playlists.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(targetIndex, item)
        return mutable
    }

    fun moveTrack(
        playlists: List<Playlist>,
        playlistId: String,
        trackId: String,
        direction: Int
    ): List<Playlist> {
        if (direction == 0) return playlists
        return playlists.map { playlist ->
            if (playlist.id != playlistId) {
                playlist
            } else {
                val index = playlist.trackIds.indexOf(trackId)
                if (index == -1) {
                    playlist
                } else {
                    val targetIndex = (index + if (direction < 0) -1 else 1)
                        .coerceIn(0, playlist.trackIds.lastIndex)
                    if (targetIndex == index) {
                        playlist
                    } else {
                        val mutable = playlist.trackIds.toMutableList()
                        val item = mutable.removeAt(index)
                        mutable.add(targetIndex, item)
                        playlist.copy(trackIds = mutable)
                    }
                }
            }
        }
    }

    fun activeTracks(allTracks: List<Track>): List<Track> {
        return allTracks.filter { it.deletedAt <= 0L }
    }

    fun recentlyAdded(allTracks: List<Track>, limit: Int = RECENTLY_ADDED_LIMIT): List<Track> {
        if (limit <= 0) return emptyList()
        return activeTracks(allTracks)
            .sortedByDescending { it.addedAt }
            .take(limit)
    }

    fun resolveTracks(playlist: Playlist, allTracks: List<Track>): List<Track> {
        val byId = activeTracks(allTracks).associateBy { it.id }
        return playlist.trackIds.mapNotNull { byId[it] }
    }

    fun missingTrackCount(playlist: Playlist, allTracks: List<Track>): Int {
        val activeIds = activeTracks(allTracks).mapTo(mutableSetOf()) { it.id }
        return playlist.trackIds.count { it !in activeIds }
    }

    fun filterSelectableTracks(allTracks: List<Track>, query: String): List<Track> {
        val q = query.trim().lowercase()
        val active = activeTracks(allTracks).sortedByDescending { it.addedAt }
        if (q.isEmpty()) return active
        return active.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
    }
}

class PlaylistStorage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<Playlist> {
        return runCatching {
            PlaylistLogic.decode(prefs.getString(KEY_PLAYLISTS_JSON, null))
        }.getOrDefault(emptyList())
    }

    fun save(playlists: List<Playlist>) {
        runCatching {
            prefs.edit().putString(KEY_PLAYLISTS_JSON, PlaylistLogic.encode(playlists)).apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "pulse_playlists"
        private const val KEY_PLAYLISTS_JSON = "playlists_json"
    }
}
