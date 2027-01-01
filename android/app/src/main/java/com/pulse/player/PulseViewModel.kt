package com.pulse.player

import com.pulse.player.ui.i18n.*

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.pulse.player.data.DownloadState
import com.pulse.player.data.DownloadTask
import com.pulse.player.data.Track
import com.pulse.player.data.TrackRepository
import com.pulse.player.data.UpdateTrackResult
import com.pulse.player.download.SearchResultItem
import com.pulse.player.download.TrackDownloader
import com.pulse.player.player.PlaybackState
import com.pulse.player.player.PlayerController
import com.pulse.player.player.PulseSleepTimer
import com.pulse.player.recognition.Recognition
import com.pulse.player.recognition.TikTokLink
import com.pulse.player.search.PreviewStopReason
import com.pulse.player.search.SearchPreviewController
import com.pulse.player.search.SearchPreviewState
import com.pulse.player.search.TikTokHistoryEntry
import com.pulse.player.search.TikTokHistoryRules
import com.pulse.player.search.TikTokHistoryStore
import com.pulse.player.search.matchLocalTrackForPreview
import com.pulse.player.sync.PulseSyncManager
import com.pulse.player.sync.SyncUiState
import com.pulse.player.ui.i18n.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

sealed interface CoverEditAction {
    data object Keep : CoverEditAction
    data object Remove : CoverEditAction
    data class Replace(val uri: Uri) : CoverEditAction
}

private const val MAX_ARTWORK_DIMENSION = 1024
private const val MAX_ARTWORK_INPUT_BYTES = 15L * 1024L * 1024L
private const val ARTWORK_JPEG_QUALITY = 88

private suspend fun importArtworkFromUri(
    context: Context,
    uri: Uri,
    artworkDir: File
): File = withContext(Dispatchers.IO) {
    val inputBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_ARTWORK_INPUT_BYTES) {
                throw IllegalArgumentException("Artwork image exceeds size limit")
            }
            out.write(buffer, 0, read)
        }
        out.toByteArray()
    } ?: throw IllegalArgumentException("Unable to open selected image")

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(inputBytes, 0, inputBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        throw IllegalArgumentException("Selected file is not a valid image")
    }

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > MAX_ARTWORK_DIMENSION * 2 ||
        bounds.outHeight / sampleSize > MAX_ARTWORK_DIMENSION * 2
    ) {
        sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = BitmapFactory.decodeByteArray(inputBytes, 0, inputBytes.size, decodeOpts)
        ?: throw IllegalArgumentException("Failed to decode selected image")

    val maxSide = maxOf(decoded.width, decoded.height)
    val finalBitmap = if (maxSide > MAX_ARTWORK_DIMENSION) {
        val scale = MAX_ARTWORK_DIMENSION.toFloat() / maxSide.toFloat()
        val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
            if (it !== decoded) decoded.recycle()
        }
    } else {
        decoded
    }

    artworkDir.mkdirs()
    val destFile = File(artworkDir, "cover_${UUID.randomUUID()}.jpg")
    var succeeded = false
    try {
        FileOutputStream(destFile).use { out ->
            val ok = finalBitmap.compress(Bitmap.CompressFormat.JPEG, ARTWORK_JPEG_QUALITY, out)
            if (!ok) throw IllegalStateException("Failed to encode artwork JPEG")
            out.fd.sync()
        }
        if (!destFile.exists() || destFile.length() <= 0L) {
            throw IllegalStateException("Saved artwork file is empty")
        }
        succeeded = true
        destFile
    } finally {
        finalBitmap.recycle()
        if (!succeeded && destFile.exists()) {
            runCatching { destFile.delete() }
        }
    }
}

private fun editResultErrorMessage(lang: AppLanguage, key: String): String = when (lang) {
    AppLanguage.RU -> when (key) {
        "title_required" -> "Введите название трека"
        "cover_error" -> "Не удалось загрузить обложку"
        "saved" -> "Трек обновлён"
        "not_found" -> "Трек не найден"
        "deleted" -> "Трек находится в корзине"
        "stale" -> "Трек был изменён. Закройте окно и попробуйте снова."
        else -> "Не удалось сохранить изменения"
    }
    AppLanguage.ES -> when (key) {
        "title_required" -> "Introduce un título"
        "cover_error" -> "No se pudo importar la portada"
        "saved" -> "Canción actualizada"
        "not_found" -> "Canción no encontrada"
        "deleted" -> "La canción está en la papelera"
        "stale" -> "La canción cambió. Cierra e inténtalo de nuevo."
        else -> "No se pudieron guardar los cambios"
    }
    AppLanguage.DE -> when (key) {
        "title_required" -> "Titel eingeben"
        "cover_error" -> "Cover konnte nicht importiert werden"
        "saved" -> "Titel aktualisiert"
        "not_found" -> "Titel nicht gefunden"
        "deleted" -> "Titel liegt im Papierkorb"
        "stale" -> "Titel wurde geändert. Schließen und erneut versuchen."
        else -> "Änderungen konnten nicht gespeichert werden"
    }
    AppLanguage.FR -> when (key) {
        "title_required" -> "Saisis un titre"
        "cover_error" -> "Impossible d’importer la pochette"
        "saved" -> "Titre mis à jour"
        "not_found" -> "Titre introuvable"
        "deleted" -> "Le titre est dans la corbeille"
        "stale" -> "Le titre a été modifié. Ferme et réessaie."
        else -> "Impossible d’enregistrer les modifications"
    }
    AppLanguage.EN -> when (key) {
        "title_required" -> "Enter a track title"
        "cover_error" -> "Couldn’t import cover image"
        "saved" -> "Track updated"
        "not_found" -> "Track not found"
        "deleted" -> "Track is in Trash"
        "stale" -> "Track changed. Close and try again."
        else -> "Couldn’t save changes"
    }
}

data class DuplicateDownloadPrompt(
    val url: String,
    val track: Track,
    val inTrash: Boolean
)

internal fun isActiveDownloadState(state: DownloadState): Boolean =
    state == DownloadState.QUEUED ||
        state == DownloadState.RESOLVING ||
        state == DownloadState.DOWNLOADING

internal sealed interface DownloadCheckResult {
    data class Allowed(val normalizedUrl: String) : DownloadCheckResult
    data object AlreadyDownloading : DownloadCheckResult
    data class AlreadyInLibrary(val track: Track) : DownloadCheckResult
    data class InTrash(val track: Track) : DownloadCheckResult
}

internal fun checkDuplicateDownload(
    rawInput: String,
    activeDownloads: List<DownloadTask>,
    activeTracks: List<Track>,
    trashedTracks: List<Track>,
    inFlightUrls: Set<String> = emptySet()
): DownloadCheckResult {
    val cleaned = rawInput.trim()
    val normalizedUrl = TrackDownloader.normalizeUrl(cleaned)
    if (normalizedUrl.isBlank()) {
        val queryKey = cleaned.lowercase()
        val sameActiveQuery = queryKey.isNotEmpty() && (
            queryKey in inFlightUrls ||
                activeDownloads.any { isActiveDownloadState(it.state) && it.url.trim().equals(cleaned, ignoreCase = true) }
            )
        return if (sameActiveQuery) DownloadCheckResult.AlreadyDownloading else DownloadCheckResult.Allowed("")
    }

    val isDownloading = normalizedUrl in inFlightUrls || activeDownloads.any { task ->
        isActiveDownloadState(task.state) && TrackDownloader.normalizeUrl(task.url) == normalizedUrl
    }
    if (isDownloading) return DownloadCheckResult.AlreadyDownloading

    activeTracks.firstOrNull { track ->
        track.deletedAt <= 0 && TrackDownloader.normalizeUrl(track.originalUrl) == normalizedUrl
    }?.let { return DownloadCheckResult.AlreadyInLibrary(it) }

    trashedTracks.firstOrNull { track ->
        track.deletedAt > 0 && TrackDownloader.normalizeUrl(track.originalUrl) == normalizedUrl
    }?.let { return DownloadCheckResult.InTrash(it) }

    return DownloadCheckResult.Allowed(normalizedUrl)
}

internal fun filterTrashedTracks(tracks: List<Track>): List<Track> =
    tracks.filter { it.deletedAt > 0 }.sortedByDescending { it.deletedAt }

internal class QueueRestorer {
    private val restored = AtomicBoolean(false)

    fun restoreIfNonEmpty(tracks: List<Track>, restore: (List<Track>) -> Unit): Boolean {
        if (tracks.isEmpty()) return false
        if (!restored.compareAndSet(false, true)) return false
        restore(tracks)
        return true
    }
}

internal suspend fun runRepositoryWrite(
    action: suspend () -> Unit,
    errorMessage: () -> String,
    onSuccess: () -> Unit = {},
    onError: (String) -> Unit
): Boolean {
    return try {
        action()
        onSuccess()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        onError(errorMessage())
        false
    }
}

internal class ActiveDownloadRegistry {
    private val urlToTaskId = ConcurrentHashMap<String, String>()
    private val taskIdToUrl = ConcurrentHashMap<String, String>()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()

    fun tryReserve(urlKey: String, taskId: String): Boolean {
        if (urlKey.isBlank()) return true
        val existing = urlToTaskId.putIfAbsent(urlKey, taskId)
        if (existing != null) return false
        taskIdToUrl[taskId] = urlKey
        return true
    }

    fun inFlightKeys(): Set<String> = urlToTaskId.keys.toSet()

    fun registerJob(taskId: String, urlKey: String, job: Job) {
        if (urlKey.isNotBlank()) {
            taskIdToUrl[taskId] = urlKey
        }
        jobs[taskId] = job
    }

    fun isCancelled(taskId: String): Boolean = cancelledIds.contains(taskId)

    fun cancel(taskId: String, destroyProcess: (String) -> Unit): Boolean {
        val job = jobs.remove(taskId)
        val urlKey = taskIdToUrl.remove(taskId)
        if (urlKey != null) {
            urlToTaskId.remove(urlKey, taskId)
        }
        val wasTracked = job != null || urlKey != null
        cancelledIds.add(taskId)
        job?.cancel()
        destroyProcess(taskId)
        return wasTracked
    }

    fun cancelAll(destroyProcess: (String) -> Unit) {
        val ids = (jobs.keys + taskIdToUrl.keys).toSet()
        ids.forEach { id -> cancel(id, destroyProcess) }
    }

    fun finish(taskId: String, urlKey: String, job: Job?) {
        if (job != null) {
            jobs.remove(taskId, job)
        } else {
            jobs.remove(taskId)
        }
        if (urlKey.isNotBlank()) {
            urlToTaskId.remove(urlKey, taskId)
            taskIdToUrl.remove(taskId, urlKey)
        } else {
            taskIdToUrl.remove(taskId)
        }
        cancelledIds.remove(taskId)
    }
}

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

    private val _duplicatePrompt = MutableStateFlow<DuplicateDownloadPrompt?>(null)
    val duplicatePrompt: StateFlow<DuplicateDownloadPrompt?> = _duplicatePrompt.asStateFlow()

    private val _isUpdatingEngine = MutableStateFlow(false)
    val isUpdatingEngine: StateFlow<Boolean> = _isUpdatingEngine.asStateFlow()

    private val queueRestorer = QueueRestorer()
    private val downloadRegistry = ActiveDownloadRegistry()
    private val historyStore = TikTokHistoryStore(application)
    private val _recognitionHistory = MutableStateFlow(historyStore.load())
    val recognitionHistory: StateFlow<List<TikTokHistoryEntry>> = _recognitionHistory.asStateFlow()

    private var previewSleepExpirySnapshot: Long = PulseSleepTimer.expiryCount
    private val previewController = SearchPreviewController(
        context = application,
        isMainPlaying = { playerController.isPlayingNow() },
        pauseMain = {
            previewSleepExpirySnapshot = PulseSleepTimer.expiryCount
            playerController.pauseForPreview()
        },
        resumeMain = {
            if (PulseSleepTimer.canResumePreview(previewSleepExpirySnapshot)) {
                playerController.resumeAfterPreview()
            }
        },
        onPreviewError = { message -> _toastMessage.value = message }
    )
    val previewState: StateFlow<SearchPreviewState> = previewController.state

    val trashedTracks: StateFlow<List<Track>> = repository.allTracks
        .map(::filterTrashedTracks)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
        playerController.onMainPlaybackRequested = { previewController.onMainPlaybackStarted() }
        if (repository.storageError.value != null) {
            _toastMessage.value = libraryStringsFor(language.value).storageWarning
        }
        playerController.connect()
        viewModelScope.launch {
            playbackState.first { it.isConnected }
            queueRestorer.restoreIfNonEmpty(tracks.value) { initialTracks ->
                playerController.restoreQueue(initialTracks)
            }
        }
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

    fun dismissDuplicatePrompt() {
        _duplicatePrompt.value = null
    }

    fun playTrack(track: Track) {
        val queue = filteredTracks.value.ifEmpty { tracks.value }
        playerController.playTrack(track, queue)
    }

    fun toggleFavorite(trackId: String) {
        viewModelScope.launch {
            runRepositoryWrite(
                action = { repository.toggleFavorite(trackId) },
                errorMessage = { libraryStringsFor(language.value).saveFavoriteError },
                onError = { _toastMessage.value = it }
            )
        }
    }

    suspend fun editTrack(
        expected: Track,
        title: String,
        artist: String,
        coverAction: CoverEditAction
    ): String? {
        val lang = language.value
        val trimmedTitle = title.trim()
        if (trimmedTitle.isBlank()) {
            return editResultErrorMessage(lang, "title_required")
        }

        return withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
            commitTrackEdit(
                expected = expected,
                trimmedTitle = trimmedTitle,
                trimmedArtist = artist.trim(),
                coverAction = coverAction,
                lang = lang
            )
        }
    }

    private suspend fun commitTrackEdit(
        expected: Track,
        trimmedTitle: String,
        trimmedArtist: String,
        coverAction: CoverEditAction,
        lang: AppLanguage
    ): String? {
        var importedFile: File? = null
        val newArtworkPath: String? = when (coverAction) {
            CoverEditAction.Keep -> expected.artworkPath
            CoverEditAction.Remove -> null
            is CoverEditAction.Replace -> {
                try {
                    importArtworkFromUri(
                        context = getApplication(),
                        uri = coverAction.uri,
                        artworkDir = repository.artworkDir
                    ).also { importedFile = it }.absolutePath
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    return editResultErrorMessage(lang, "cover_error")
                }
            }
        }

        return try {
            when (
                repository.updateTrackMetadata(
                    expected = expected,
                    title = trimmedTitle,
                    artist = trimmedArtist,
                    artworkPath = newArtworkPath
                )
            ) {
                is UpdateTrackResult.Updated -> {
                    _toastMessage.value = editResultErrorMessage(lang, "saved")
                    null
                }
                UpdateTrackResult.NotFound -> {
                    importedFile?.let { runCatching { it.delete() } }
                    editResultErrorMessage(lang, "not_found")
                }
                UpdateTrackResult.Deleted -> {
                    importedFile?.let { runCatching { it.delete() } }
                    editResultErrorMessage(lang, "deleted")
                }
                UpdateTrackResult.Stale -> {
                    importedFile?.let { runCatching { it.delete() } }
                    editResultErrorMessage(lang, "stale")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            editResultErrorMessage(lang, "save_error")
        }
    }

    fun deleteTrack(trackId: String) {
        viewModelScope.launch {
            runRepositoryWrite(
                action = { repository.deleteTrack(trackId) },
                errorMessage = { libraryStringsFor(language.value).deleteTrackError },
                onSuccess = {
                    playerController.removeTrack(trackId)
                    _toastMessage.value = libraryStringsFor(language.value).trackMovedToTrash
                },
                onError = { _toastMessage.value = it }
            )
        }
    }

    fun restoreTrack(trackId: String) {
        viewModelScope.launch {
            runRepositoryWrite(
                action = { repository.restoreTrack(trackId) },
                errorMessage = { libraryStringsFor(language.value).restoreTrackError },
                onSuccess = {
                    _toastMessage.value = libraryStringsFor(language.value).trackRestored
                },
                onError = { _toastMessage.value = it }
            )
        }
    }

    override fun onTikTokMatch(match: Recognition.Match) {
        val updated = TikTokHistoryRules.append(
            existing = _recognitionHistory.value,
            title = match.title,
            artist = match.artist,
            recognizedAt = System.currentTimeMillis()
        )
        _recognitionHistory.value = updated
        historyStore.save(updated)
    }

    fun clearRecognitionHistory() {
        _recognitionHistory.value = emptyList()
        historyStore.clear()
    }

    fun toggleSearchPreview(item: SearchResultItem) {
        val str = searchStageStringsFor(language.value)
        val matched = matchLocalTrackForPreview(item, tracks.value)
        if (matched == null) {
            _toastMessage.value = str.previewUnavailable
            return
        }
        previewController.toggle(
            itemId = item.id,
            audioPath = matched.audioPath,
            unavailableMessage = str.previewUnavailable
        )
    }

    fun stopPreviewOnLifecycleStop() {
        previewController.onHostStop()
    }

    fun clearSearchResults() {
        previewController.stop(PreviewStopReason.CLEARED)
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

        val currentTrashed = filterTrashedTracks(repository.allTracks.value)
        val extracted = TrackDownloader.extractUrl(cleaned)
        val check = checkDuplicateDownload(
            rawInput = cleaned,
            activeDownloads = _downloads.value,
            activeTracks = tracks.value,
            trashedTracks = currentTrashed,
            inFlightUrls = downloadRegistry.inFlightKeys()
        )
        val normalizedUrl = when (check) {
            DownloadCheckResult.AlreadyDownloading -> {
                _toastMessage.value = libraryStringsFor(language.value).downloadAlreadyInProgress
                return
            }
            is DownloadCheckResult.AlreadyInLibrary -> {
                _duplicatePrompt.value = DuplicateDownloadPrompt(
                    url = extracted ?: cleaned,
                    track = check.track,
                    inTrash = false
                )
                return
            }
            is DownloadCheckResult.InTrash -> {
                _duplicatePrompt.value = DuplicateDownloadPrompt(
                    url = extracted ?: cleaned,
                    track = check.track,
                    inTrash = true
                )
                return
            }
            is DownloadCheckResult.Allowed -> check.normalizedUrl
        }

        if (!pulseApp.engineReady.value) {
            _toastMessage.value = CopyText.Starting.text(language.value)
            pulseApp.initDownloadEngine()
            return
        }

        val taskId = UUID.randomUUID().toString()
        val reservationKey = normalizedUrl.ifBlank { cleaned.lowercase() }
        if (!downloadRegistry.tryReserve(reservationKey, taskId)) {
            _toastMessage.value = libraryStringsFor(language.value).downloadAlreadyInProgress
            return
        }

        val initialTask = DownloadTask(
            id = taskId,
            url = extracted ?: cleaned,
            title = if (extracted == null) CopyText.Search.text(language.value) + ": $cleaned" else CopyText.Info.text(language.value),
            statusText = CopyText.Queue.text(language.value),
            source = if (extracted != null) TrackDownloader.detectSource(extracted) else com.pulse.player.data.TrackSource.YOUTUBE_MUSIC
        )
        _downloads.update { listOf(initialTask) + it }

        lateinit var job: Job
        job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val track = downloader.download(cleaned, taskId) { transform ->
                    if (downloadRegistry.isCancelled(taskId)) return@download
                    _downloads.update { list ->
                        list.map { if (it.id == taskId) it.transform() else it }
                    }
                }
                if (downloadRegistry.isCancelled(taskId)) return@launch
                _toastMessage.value = CopyText.Saved.text(language.value) + ": ${track.title}"
                delay(2200L)
                _downloads.update { list -> list.filterNot { it.id == taskId } }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                if (downloadRegistry.isCancelled(taskId)) return@launch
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
            } finally {
                downloadRegistry.finish(taskId, reservationKey, job)
            }
        }
        downloadRegistry.registerJob(taskId, reservationKey, job)
        job.start()
    }

    fun cancelDownloadTask(taskId: String) {
        val task = _downloads.value.firstOrNull { it.id == taskId }
        val isActiveTask = task != null && isActiveDownloadState(task.state)
        val wasTracked = downloadRegistry.cancel(taskId) { id ->
            viewModelScope.launch(Dispatchers.IO) {
                downloader.cancel(id)
            }
        }
        _downloads.update { list -> list.filterNot { it.id == taskId } }
        if (isActiveTask || wasTracked) {
            _toastMessage.value = libraryStringsFor(language.value).downloadCancelled
        }
    }

    fun dismissDownloadTask(taskId: String) {
        val task = _downloads.value.firstOrNull { it.id == taskId }
        if (task != null && isActiveDownloadState(task.state)) {
            cancelDownloadTask(taskId)
        } else {
            _downloads.update { list -> list.filterNot { it.id == taskId } }
        }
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
        if (repository.storageError.value != null) {
            _toastMessage.value = libraryStringsFor(language.value).storageWarning
            return
        }
        viewModelScope.launch {
            val res = syncManager.syncNow()
            res.onSuccess { msg -> _toastMessage.value = msg }
        }
    }

    override fun onCleared() {
        downloadRegistry.cancelAll { id ->
            CoroutineScope(Dispatchers.IO).launch {
                downloader.cancel(id)
            }
        }
        playerController.release()
        previewController.release()
        super.onCleared()
    }
}
