package com.pulse.player

import com.pulse.player.ui.i18n.*

import android.app.Application
import android.content.Context
import androidx.lifecycle.viewModelScope
import com.pulse.player.data.DownloadState
import com.pulse.player.data.DownloadTask
import com.pulse.player.data.Track
import com.pulse.player.data.TrackRepository
import com.pulse.player.download.SearchResultItem
import com.pulse.player.download.TrackDownloader
import com.pulse.player.player.PlaybackState
import com.pulse.player.player.PlayerController
import com.pulse.player.recognition.TikTokLink
import com.pulse.player.sync.PulseSyncManager
import com.pulse.player.sync.SyncUiState
import com.pulse.player.ui.i18n.AppLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class PulseViewModel(application: Application) : RecognitionViewModel(application) {

    private val pulseApp = application as PulseApplication
    private val repository = TrackRepository(application)
    private val downloader = TrackDownloader(application, repository)
    private val syncManager = PulseSyncManager(application, repository)
    val playerController = PlayerController(application)

    val tracks: StateFlow<List<Track>> = repository.tracks
    val playbackState: StateFlow<PlaybackState> = playerController.state
    val syncState: StateFlow<SyncUiState> = syncManager.state
    val engineReady: StateFlow<Boolean> = pulseApp.engineReady
    val engineError: StateFlow<String?> = pulseApp.engineError

    private val appPrefs = application.getSharedPreferences("pulse_app_prefs", Context.MODE_PRIVATE)
    private val _language = MutableStateFlow(
        AppLanguage.fromCode(appPrefs.getString("app_lang", AppLanguage.EN.code))
    )
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    fun setLanguage(lang: AppLanguage) {
        appPrefs.edit().putString("app_lang", lang.code).apply()
        _language.value = lang
    }

    private val _downloads = MutableStateFlow<List<DownloadTask>>(emptyList())
    val downloads: StateFlow<List<DownloadTask>> = _downloads.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SearchResultItem>>(emptyList())
    val searchResults: StateFlow<List<SearchResultItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _onlyFavorites = MutableStateFlow(false)
    val onlyFavorites: StateFlow<Boolean> = _onlyFavorites.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isUpdatingEngine = MutableStateFlow(false)
    val isUpdatingEngine: StateFlow<Boolean> = _isUpdatingEngine.asStateFlow()

    val filteredTracks: StateFlow<List<Track>> = combine(
        tracks,
        searchQuery,
        onlyFavorites
    ) { list, query, favOnly ->
        list.filter { track ->
            val matchesFav = !favOnly || track.isFavorite
            val matchesQuery = query.isBlank() ||
                track.title.contains(query, ignoreCase = true) ||
                track.artist.contains(query, ignoreCase = true)
            matchesFav && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentTrack: StateFlow<Track?> = combine(tracks, playbackState) { list, state ->
        list.firstOrNull { it.id == state.currentTrackId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        playerController.connect()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleOnlyFavorites() {
        _onlyFavorites.value = !_onlyFavorites.value
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun playTrack(track: Track) {
        val queue = filteredTracks.value.ifEmpty { tracks.value }
        playerController.playTrack(track, queue)
    }

    fun toggleFavorite(trackId: String) {
        viewModelScope.launch {
            repository.toggleFavorite(trackId)
        }
    }

    fun deleteTrack(trackId: String) {
        viewModelScope.launch {
            repository.deleteTrack(trackId)
        }
    }

    fun clearSearchResults() {
        _searchResults.value = emptyList()
    }

    fun submitQueryOrUrl(rawInput: String, shared: Boolean = false) {
        val cleaned = rawInput.trim()
        if (cleaned.isBlank()) {
            _toastMessage.value = CopyText.Input.text(language.value)
            return
        }
        // Both Android shares and pasted links must bypass yt-dlp for TikTok.
        val link = TikTokLink.fromText(cleaned)
        if (link != null) {
            selectLink(link, shared)
        } else if (shared || TrackDownloader.extractUrl(cleaned) != null) {
            enqueueDownload(cleaned)
        } else {
            searchTracksByName(cleaned)
        }
    }

    val downloadInput = MutableStateFlow("")
    private var searchJob: kotlinx.coroutines.Job? = null

    fun searchMatch(query: String) {
        downloadInput.value = query
        searchTracksByName(query)
    }

    private fun searchTracksByName(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _isSearching.value = true
            _searchResults.value = emptyList()
            if (!pulseApp.engineReady.value) {
                pulseApp.initDownloadEngine()
                if (withTimeoutOrNull(15000) { pulseApp.engineReady.first { it } } == null) {
                    _isSearching.value = false
                    _toastMessage.value = CopyText.Starting.text(language.value)
                    return@launch
                }
            }
            val response = runCatching { downloader.searchTracks(query, limit = 5) }
            if (!isActive) return@launch
            response.onSuccess { results ->
                _searchResults.value = results
                if (results.isEmpty()) _toastMessage.value = CopyText.Empty.text(language.value) + " «$query»"
            }.onFailure { _toastMessage.value = CopyText.SearchError.text(language.value) + ": ${it.localizedMessage}" }
            _isSearching.value = false
        }
    }

    fun enqueueDownload(rawInput: String) {
        val cleaned = rawInput.trim()
        if (cleaned.isBlank()) {
            _toastMessage.value = CopyText.Input.text(language.value)
            return
        }

        if (!pulseApp.engineReady.value) {
            _toastMessage.value = CopyText.Starting.text(language.value)
            pulseApp.initDownloadEngine()
            return
        }

        val extracted = TrackDownloader.extractUrl(cleaned)
        val taskId = UUID.randomUUID().toString()
        val initialTask = DownloadTask(
            id = taskId,
            url = extracted ?: cleaned,
            title = if (extracted == null) CopyText.Search.text(language.value) + ": $cleaned" else CopyText.Info.text(language.value),
            statusText = CopyText.Queue.text(language.value),
            source = if (extracted != null) TrackDownloader.detectSource(extracted) else com.pulse.player.data.TrackSource.YOUTUBE_MUSIC
        )
        _downloads.update { listOf(initialTask) + it }

        viewModelScope.launch {
            runCatching {
                downloader.download(cleaned, taskId) { transform ->
                    _downloads.update { list ->
                        list.map { if (it.id == taskId) it.transform() else it }
                    }
                }
            }.onSuccess { track ->
                _toastMessage.value = CopyText.Saved.text(language.value) + ": ${track.title}"
                delay(2200L)
                dismissDownloadTask(taskId)
            }.onFailure { err ->
                _downloads.update { list ->
                    list.map {
                        if (it.id == taskId) {
                            it.copy(
                                state = DownloadState.FAILED,
                                statusText = CopyText.Failed.text(language.value),
                                errorMessage = err.localizedMessage ?: CopyText.Unknown.text(language.value)
                            )
                        } else it
                    }
                }
            }
        }
    }

    fun dismissDownloadTask(taskId: String) {
        _downloads.update { list -> list.filterNot { it.id == taskId } }
    }

    fun updateYtDlp() {
        if (_isUpdatingEngine.value) return
        viewModelScope.launch {
            _isUpdatingEngine.value = true
            val result = runCatching { downloader.updateYtDlp() }
                .getOrElse { CopyText.UpdateError.text(language.value) + ": ${it.localizedMessage}" }
            _toastMessage.value = result
            _isUpdatingEngine.value = false
        }
    }

    fun getStorageFormatted(): String {
        val bytes = repository.getTotalStorageBytes()
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(if (language.value == AppLanguage.RU) "%.1f МБ" else if (language.value == AppLanguage.FR) "%.1f Mo" else "%.1f MB", mb)
    }

    fun syncAuth(serverUrl: String, username: String, password: String, isRegister: Boolean) {
        viewModelScope.launch {
            val res = syncManager.authenticate(serverUrl, username, password, isRegister)
            res.onSuccess { user ->
                _toastMessage.value = CopyText.Signed.text(language.value) + " $user"
                syncNow()
            }
        }
    }

    fun syncLogout() {
        syncManager.logout()
        _toastMessage.value = CopyText.Logout.text(language.value)
    }

    fun syncNow() {
        viewModelScope.launch {
            val res = syncManager.syncNow()
            res.onSuccess { msg -> _toastMessage.value = msg }
        }
    }

    override fun onCleared() {
        playerController.release()
        super.onCleared()
    }
}
