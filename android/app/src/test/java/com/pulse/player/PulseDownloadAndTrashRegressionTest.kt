package com.pulse.player

import com.pulse.player.data.DownloadState
import com.pulse.player.data.DownloadTask
import com.pulse.player.data.Track
import com.pulse.player.data.TrackSource
import com.pulse.player.download.TrackDownloader
import com.pulse.player.download.runCancellableDownloadSteps
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.libraryStringsFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.file.Files

class PulseDownloadAndTrashRegressionTest {

    private fun sampleTrack(
        id: String,
        originalUrl: String = "",
        deletedAt: Long = 0L
    ) = Track(
        id = id,
        title = "Song $id",
        artist = "Artist",
        source = TrackSource.YOUTUBE_MUSIC,
        audioPath = "/tmp/$id.m4a",
        originalUrl = originalUrl,
        deletedAt = deletedAt
    )

    @Test
    fun normalizeUrl_preservesVideoIdCaseAndNormalizesHostAndTrailingSlash() {
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            TrackDownloader.normalizeUrl("  HTTPS://WWW.YOUTUBE.COM/watch?v=dQw4w9WgXcQ  ")
        )
        assertEquals(
            "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT",
            TrackDownloader.normalizeUrl("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT/")
        )
        assertEquals("", TrackDownloader.normalizeUrl(""))
        assertEquals("", TrackDownloader.normalizeUrl("   "))
        assertEquals("", TrackDownloader.normalizeUrl("Daft Punk One More Time"))
    }

    @Test
    fun checkDuplicateDownload_blocksSameNonblankUrlInLibraryTrashOrActiveAndIgnoresBlankUrls() {
        val activeUrl = "https://www.youtube.com/watch?v=AbCdEf12345"
        val trashUrl = "https://open.spotify.com/track/TrackId999"
        val runningUrl = "https://soundcloud.com/artist/song"
        val failedUrl = "https://soundcloud.com/artist/retry-me"

        val activeTracks = listOf(
            sampleTrack(id = "t-blank", originalUrl = ""),
            sampleTrack(id = "t-active", originalUrl = activeUrl, deletedAt = 0L)
        )
        val trashedTracks = listOf(
            sampleTrack(id = "t-trash", originalUrl = "$trashUrl/", deletedAt = 1_700_000_000L)
        )
        val downloads = listOf(
            DownloadTask(id = "d-run", url = runningUrl, state = DownloadState.DOWNLOADING),
            DownloadTask(id = "d-fail", url = failedUrl, state = DownloadState.FAILED)
        )

        // Blank originalUrl in library must never cause false duplicate for a search query or URL.
        assertTrue(
            checkDuplicateDownload("Some song name", downloads, activeTracks, trashedTracks)
                is DownloadCheckResult.Allowed
        )
        assertTrue(
            checkDuplicateDownload("https://youtu.be/brandNewId", downloads, activeTracks, trashedTracks)
                is DownloadCheckResult.Allowed
        )

        // Same nonblank URL already in library -> AlreadyInLibrary
        val libHit = checkDuplicateDownload(
            "HTTPS://WWW.YOUTUBE.COM/watch?v=AbCdEf12345",
            downloads,
            activeTracks,
            trashedTracks
        )
        assertTrue(libHit is DownloadCheckResult.AlreadyInLibrary)
        assertEquals("t-active", (libHit as DownloadCheckResult.AlreadyInLibrary).track.id)

        // Same nonblank URL in Trash -> InTrash
        val trashHit = checkDuplicateDownload(trashUrl, downloads, activeTracks, trashedTracks)
        assertTrue(trashHit is DownloadCheckResult.InTrash)
        assertEquals("t-trash", (trashHit as DownloadCheckResult.InTrash).track.id)

        // Same nonblank URL currently downloading -> AlreadyDownloading
        assertEquals(
            DownloadCheckResult.AlreadyDownloading,
            checkDuplicateDownload("$runningUrl/", downloads, activeTracks, trashedTracks)
        )

        // Previously failed URL can be retried
        assertTrue(
            checkDuplicateDownload(failedUrl, downloads, activeTracks, trashedTracks)
                is DownloadCheckResult.Allowed
        )
    }

    @Test
    fun activeDownloadRegistry_preventsSimultaneousUrlAndRealCancelsJobAndProcess() = runBlocking {
        val registry = ActiveDownloadRegistry()
        val urlKey = "https://www.youtube.com/watch?v=SameTrackId"
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val destroyedIds = mutableListOf<String>()

        assertTrue(registry.tryReserve(urlKey, "task-1"))
        // Simultaneous reservation for the exact same URL must be rejected.
        assertFalse(registry.tryReserve(urlKey, "task-2"))

        val job = launch(Dispatchers.Default, start = CoroutineStart.LAZY) {
            started.complete(Unit)
            gate.await()
        }
        registry.registerJob("task-1", urlKey, job)
        job.start()
        started.await()

        val cancelled = registry.cancel("task-1") { id -> destroyedIds.add(id) }
        assertTrue(cancelled)
        assertTrue(registry.isCancelled("task-1"))
        assertEquals(listOf("task-1"), destroyedIds)
        job.join()
        assertTrue(job.isCancelled)

        // Immediately after cancel, a new task for the same URL can be reserved,
        // and late cleanup from task-1 must not evict task-2.
        assertTrue(registry.tryReserve(urlKey, "task-2"))
        registry.finish("task-1", urlKey, job)
        assertFalse(registry.tryReserve(urlKey, "task-3"))
        registry.finish("task-2", urlKey, null)
        assertTrue(registry.tryReserve(urlKey, "task-3"))
    }

    @Test
    fun runCancellableDownloadSteps_ensuresActiveBeforeExecuteAndBeforeAddTrackWithoutDeletingFiles() = runBlocking {
        val tempFile = Files.createTempFile("pulse-user-audio", ".m4a").toFile()
        try {
            tempFile.writeText("audio-bytes")

            // 1. Cancelled before execute -> ensureActive stops before execute and addTrack.
            var executedBeforeCancel = false
            var addedBeforeCancel = false
            var caughtCancel1 = false
            val job1 = launch(Dispatchers.Default) {
                this.cancel()
                try {
                    runCancellableDownloadSteps(
                        execute = { executedBeforeCancel = true },
                        buildTrack = { sampleTrack("x") },
                        addTrack = { addedBeforeCancel = true },
                        saveErrorMessage = { "save error" }
                    )
                } catch (e: CancellationException) {
                    caughtCancel1 = true
                    throw e
                }
            }
            job1.join()
            assertTrue(caughtCancel1)
            assertFalse(executedBeforeCancel)
            assertFalse(addedBeforeCancel)
            assertTrue(tempFile.exists())

            // 2. Cancelled during execute -> addTrack never runs and file is never deleted.
            var executedDuring = false
            var addedAfterCancel = false
            var caughtCancel2 = false
            val job2 = launch(Dispatchers.Default) {
                try {
                    runCancellableDownloadSteps(
                        execute = {
                            executedDuring = true
                            this.cancel()
                        },
                        buildTrack = { sampleTrack("y") },
                        addTrack = { addedAfterCancel = true },
                        saveErrorMessage = { "save error" }
                    )
                } catch (e: CancellationException) {
                    caughtCancel2 = true
                    throw e
                }
            }
            job2.join()
            assertTrue(executedDuring)
            assertFalse(addedAfterCancel)
            assertTrue(caughtCancel2)
            assertTrue(tempFile.exists())
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun runCancellableDownloadSteps_wrapsRepositoryWriteErrorsWithLocalizedMessage() = runBlocking {
        var thrownMessage: String? = null
        try {
            runCancellableDownloadSteps(
                execute = {},
                buildTrack = { sampleTrack("z") },
                addTrack = { throw IOException("disk full") },
                saveErrorMessage = { libraryStringsFor(AppLanguage.RU).saveTrackError }
            )
        } catch (e: IllegalStateException) {
            thrownMessage = e.message
        }
        assertEquals(libraryStringsFor(AppLanguage.RU).saveTrackError, thrownMessage)
    }

    @Test
    fun filterTrashedTracks_returnsOnlyDeletedTracksSortedNewestFirst() {
        val tracks = listOf(
            sampleTrack(id = "active", deletedAt = 0L),
            sampleTrack(id = "old-trash", deletedAt = 100L),
            sampleTrack(id = "new-trash", deletedAt = 500L)
        )
        val trashed = filterTrashedTracks(tracks)
        assertEquals(listOf("new-trash", "old-trash"), trashed.map { it.id })
    }

    @Test
    fun queueRestorer_callsRestoreOnceOnlyWhenNonEmpty() {
        val restorer = QueueRestorer()
        var callCount = 0
        val restoredIds = mutableListOf<String>()

        assertFalse(restorer.restoreIfNonEmpty(emptyList()) { callCount++ })
        assertEquals(0, callCount)

        val tracks = listOf(sampleTrack("1"), sampleTrack("2"))
        assertTrue(restorer.restoreIfNonEmpty(tracks) {
            callCount++
            restoredIds.addAll(it.map(Track::id))
        })
        assertEquals(1, callCount)
        assertEquals(listOf("1", "2"), restoredIds)

        // Second call must be ignored.
        assertFalse(restorer.restoreIfNonEmpty(tracks) { callCount++ })
        assertEquals(1, callCount)
    }

    @Test
    fun runRepositoryWrite_emitsLocalizedErrorOnFailureAndRunsSuccessCallbackOnlyOnSuccess() = runBlocking {
        var removedFromPlayer = false
        var errorShown: String? = null

        val failedOk = runRepositoryWrite(
            action = { throw IOException("readonly") },
            errorMessage = { libraryStringsFor(AppLanguage.DE).deleteTrackError },
            onSuccess = { removedFromPlayer = true },
            onError = { errorShown = it }
        )
        assertFalse(failedOk)
        assertFalse(removedFromPlayer)
        assertEquals(libraryStringsFor(AppLanguage.DE).deleteTrackError, errorShown)

        errorShown = null
        val successOk = runRepositoryWrite(
            action = {},
            errorMessage = { libraryStringsFor(AppLanguage.DE).deleteTrackError },
            onSuccess = { removedFromPlayer = true },
            onError = { errorShown = it }
        )
        assertTrue(successOk)
        assertTrue(removedFromPlayer)
        assertEquals(null, errorShown)
    }

    @Test
    fun libraryStrings_completeAndLocalizedAcrossAllFiveLanguages() {
        val byLang = AppLanguage.entries.associateWith { libraryStringsFor(it) }
        assertEquals(5, byLang.size)

        byLang.forEach { (lang, str) ->
            val allFields = listOf(
                str.saveTrackError,
                str.saveFavoriteError,
                str.deleteTrackError,
                str.restoreTrackError,
                str.confirmDeleteTitle,
                str.confirmDeleteMessage("Test Track"),
                str.confirmDeleteAction,
                str.cancelAction,
                str.trackMovedToTrash,
                str.trashTitle,
                str.trashEmpty,
                str.restoreAction,
                str.trackRestored,
                str.duplicateTitle,
                str.duplicateLibraryMessage("Test Track"),
                str.duplicateTrashMessage("Test Track"),
                str.playExistingAction,
                str.closeAction,
                str.downloadAlreadyInProgress,
                str.cancelDownload,
                str.downloadCancelled
            )
            allFields.forEach { value ->
                assertTrue("Blank string for $lang", value.isNotBlank())
            }
            assertTrue(str.confirmDeleteMessage("Track X").contains("Track X"))
            assertTrue(str.duplicateLibraryMessage("Track X").contains("Track X"))
            assertTrue(str.duplicateTrashMessage("Track X").contains("Track X"))
        }

        // Verify distinct translations across languages
        assertNotEquals(byLang[AppLanguage.EN]?.trashTitle, byLang[AppLanguage.RU]?.trashTitle)
        assertNotEquals(byLang[AppLanguage.EN]?.trashTitle, byLang[AppLanguage.ES]?.trashTitle)
        assertNotEquals(byLang[AppLanguage.EN]?.trashTitle, byLang[AppLanguage.DE]?.trashTitle)
        assertNotEquals(byLang[AppLanguage.EN]?.trashTitle, byLang[AppLanguage.FR]?.trashTitle)
    }
}
