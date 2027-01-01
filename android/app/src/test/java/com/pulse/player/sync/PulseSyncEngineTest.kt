package com.pulse.player.sync

import com.pulse.player.data.Track
import com.pulse.player.data.TrackSource
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class PulseSyncEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private class FakeSyncTrackStore(
        override val audioDir: File,
        override val artworkDir: File,
        initial: List<Track> = emptyList(),
        private val onBeforeMergeSynced: ((Track) -> Unit)? = null,
        private val onBeforeAddTrack: ((Track) -> Unit)? = null
    ) : SyncTrackStore {
        private val lock = Any()
        private val items = initial.toMutableList()
        val addAttempts = AtomicInteger(0)

        override fun allTracks(): List<Track> = synchronized(lock) { items.toList() }

        override suspend fun addTrack(track: Track) {
            addAttempts.incrementAndGet()
            onBeforeAddTrack?.invoke(track)
            synchronized(lock) {
                if (items.any { it.id == track.id }) {
                    return
                }
                items.add(0, track)
            }
        }

        override suspend fun mergeSynced(expected: Track, merged: Track): Boolean {
            onBeforeMergeSynced?.invoke(expected)
            return synchronized(lock) {
                val idx = items.indexOfFirst { it.id == expected.id }
                if (idx == -1 || items[idx] != expected) {
                    false
                } else {
                    items[idx] = merged
                    true
                }
            }
        }

        fun seedDirectly(track: Track) {
            synchronized(lock) {
                if (items.none { it.id == track.id }) {
                    items.add(0, track)
                }
            }
        }

        fun mutateDirectly(id: String, transform: (Track) -> Track) {
            synchronized(lock) {
                val idx = items.indexOfFirst { it.id == id }
                if (idx != -1) {
                    items[idx] = transform(items[idx])
                }
            }
        }
    }

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val query: String?,
        val authHeader: String?,
        val bodyText: String
    )

    private fun withTestServer(
        handler: (HttpExchange, RecordedRequest) -> Unit,
        block: suspend kotlinx.coroutines.CoroutineScope.(baseUrl: String, requests: List<RecordedRequest>) -> Unit
    ) = runBlocking {
        val requests = CopyOnWriteArrayList<RecordedRequest>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val executor = Executors.newCachedThreadPool()
        server.executor = executor
        server.createContext("/") { exchange ->
            val rawBody = exchange.requestBody.readBytes()
            val recorded = RecordedRequest(
                method = exchange.requestMethod,
                path = exchange.requestURI.path,
                query = exchange.requestURI.query,
                authHeader = exchange.requestHeaders.getFirst("Authorization"),
                bodyText = String(rawBody, StandardCharsets.UTF_8)
            )
            requests.add(recorded)
            try {
                handler(exchange, recorded)
            } finally {
                exchange.close()
            }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            block(baseUrl, requests)
        } finally {
            server.stop(0)
            executor.shutdownNow()
        }
    }

    private fun sendJson(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun sendBytes(exchange: HttpExchange, status: Int, contentType: String, bytes: ByteArray) {
        exchange.responseHeaders.add("Content-Type", contentType)
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun createLocalAudio(dir: File, name: String, content: String = "M4A_DATA"): File {
        return File(dir, name).apply { writeText(content) }
    }

    private fun extractMultipartMetaJson(multipartBody: String): String {
        val marker = "name=\"meta\""
        val startIdx = multipartBody.indexOf(marker)
        assertTrue("Multipart body should contain meta part", startIdx >= 0)
        val headerEnd = multipartBody.indexOf("\r\n\r\n", startIdx)
        assertTrue(headerEnd >= 0)
        val valueStart = headerEnd + 4
        val nextBoundary = multipartBody.indexOf("\r\n--", valueStart)
        assertTrue(nextBoundary > valueStart)
        return multipartBody.substring(valueStart, nextBoundary)
    }

    @Test
    fun sync_rejectsV1ServerBeforeAnyTransfers() {
        val audioDir = tempFolder.newFolder("audio")
        val artDir = tempFolder.newFolder("art")
        val localFile = createLocalAudio(audioDir, "local-1.m4a")
        val store = FakeSyncTrackStore(
            audioDir = audioDir,
            artworkDir = artDir,
            initial = listOf(
                Track(
                    id = "local-1",
                    title = "Local Only",
                    artist = "Artist",
                    source = TrackSource.LOCAL,
                    audioPath = localFile.absolutePath,
                    favoriteRevision = 2L,
                    metadataRevision = 1L
                )
            )
        )
        val engine = PulseSyncEngine(store)

        withTestServer({ exchange, req ->
            if (req.method == "GET" && req.path == "/api/tracks") {
                // Legacy v1 response without syncVersion: 2
                sendJson(exchange, 200, """{"tracks":[{"id":"remote-1","title":"Remote","artist":"R"}]}""")
            } else {
                sendJson(exchange, 500, """{"error":"should not transfer on v1"}""")
            }
        }) { baseUrl, requests ->
            val result = engine.sync(baseUrl, "tok-123")
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is PulseSyncEngine.UnsupportedSyncVersionException)
            assertEquals(1, requests.size)
            assertEquals("GET", requests[0].method)
            assertEquals("/api/tracks", requests[0].path)
            assertEquals("includeDeleted=1", requests[0].query)
            assertEquals("Bearer tok-123", requests[0].authHeader)
            assertEquals(1, store.allTracks().size)
        }
    }

    @Test
    fun sync_rejectsUntrustedPublicHttpBeforeNetworkCall() {
        val store = FakeSyncTrackStore(tempFolder.newFolder("a"), tempFolder.newFolder("b"))
        val engine = PulseSyncEngine(store)

        val result = runBlocking { engine.sync("http://example.com:8787", "tok") }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun sync_uploadsWithRevisionsDownloadsWithUniqueFilesAndSkipsTombstones() {
        val audioDir = tempFolder.newFolder("audio")
        val artDir = tempFolder.newFolder("art")

        val localUploadFile = createLocalAudio(audioDir, "local-up.m4a", "UPLOAD_AUDIO")
        val localTombstoneRemoteActive = Track(
            id = "tomb-local",
            title = "Deleted Locally",
            artist = "A",
            source = TrackSource.LOCAL,
            audioPath = "",
            deletedAt = 1_700_000_000_000L
        )
        val localActiveRemoteTombstoneFile = createLocalAudio(audioDir, "tomb-remote.m4a", "KEEP_LOCAL_FILE")
        val localActiveRemoteTombstone = Track(
            id = "tomb-remote",
            title = "Deleted On PC",
            artist = "B",
            source = TrackSource.LOCAL,
            audioPath = localActiveRemoteTombstoneFile.absolutePath,
            deletedAt = 0L
        )
        val localUpload = Track(
            id = "local-up",
            title = "Upload Me",
            artist = "Uploader",
            source = TrackSource.YOUTUBE_MUSIC,
            audioPath = localUploadFile.absolutePath,
            isFavorite = true,
            favoriteRevision = 4L,
            metadataRevision = 3L,
            originalUrl = "https://youtu.be/upload1"
        )
        // Pre-existing colliding filename on disk for remote-down; must NOT be overwritten
        val collidingFile = File(audioDir, "remote-down.m4a").apply { writeText("DO_NOT_OVERWRITE") }

        val store = FakeSyncTrackStore(
            audioDir = audioDir,
            artworkDir = artDir,
            initial = listOf(localUpload, localTombstoneRemoteActive, localActiveRemoteTombstone)
        )
        val engine = PulseSyncEngine(store)

        withTestServer({ exchange, req ->
            when {
                req.method == "GET" && req.path == "/api/tracks" -> {
                    val resp = RemoteTracksResponse(
                        syncVersion = 2,
                        tracks = listOf(
                            RemoteTrackDto(
                                id = "remote-down",
                                title = "From PC",
                                artist = "PC Artist",
                                source = "SPOTIFY",
                                durationMs = 200_000L,
                                addedAt = 5000L,
                                isFavorite = true,
                                originalUrl = "https://open.spotify.com/track/xyz",
                                hasArtwork = true,
                                favoriteRevision = 7L,
                                metadataRevision = 2L,
                                deletedAt = 0L
                            ),
                            RemoteTrackDto(
                                id = "tomb-local",
                                title = "Still Active On PC",
                                artist = "A",
                                deletedAt = 0L
                            ),
                            RemoteTrackDto(
                                id = "tomb-remote",
                                title = "Tombstone On PC",
                                artist = "B",
                                deletedAt = 1_700_000_005_000L
                            ),
                            RemoteTrackDto(
                                id = "../evil-traversal",
                                title = "Bad",
                                artist = "Bad",
                                deletedAt = 0L
                            )
                        )
                    )
                    sendJson(exchange, 200, json.encodeToString(resp))
                }
                req.method == "POST" && req.path == "/api/sync/upload" -> {
                    sendJson(exchange, 200, """{"status":"uploaded"}""")
                }
                req.method == "GET" && req.path == "/api/tracks/remote-down/audio" -> {
                    sendBytes(exchange, 200, "audio/mp4", "DOWNLOADED_M4A".toByteArray())
                }
                req.method == "GET" && req.path == "/api/tracks/remote-down/artwork" -> {
                    sendBytes(exchange, 200, "image/jpeg", "JPEG_BYTES".toByteArray())
                }
                else -> sendJson(exchange, 404, """{"error":"unexpected ${req.method} ${req.path}"}""")
            }
        }) { baseUrl, requests ->
            val report = engine.sync(baseUrl, "tok-v2").getOrThrow()

            assertEquals(1, report.uploaded)
            assertEquals(1, report.downloaded)
            assertEquals(2, report.skippedTombstones)
            // Unsafe ID should be reported as a partial error without aborting other tracks
            assertEquals(1, report.errors.size)

            // Verify upload payload contained revisions
            val uploadReq = requests.first { it.method == "POST" && it.path == "/api/sync/upload" }
            val metaObj = json.parseToJsonElement(extractMultipartMetaJson(uploadReq.bodyText)).jsonObject
            assertEquals("local-up", metaObj["id"]?.jsonPrimitive?.content)
            assertEquals(4L, metaObj["favoriteRevision"]?.jsonPrimitive?.long)
            assertEquals(3L, metaObj["metadataRevision"]?.jsonPrimitive?.long)
            assertEquals(true, metaObj["isFavorite"]?.jsonPrimitive?.boolean)

            // Verify no DELETE was ever sent and local file for remote tombstone still exists untouched
            assertTrue(requests.none { it.method == "DELETE" })
            assertTrue(localActiveRemoteTombstoneFile.exists())
            assertEquals("KEEP_LOCAL_FILE", localActiveRemoteTombstoneFile.readText())
            // Verify local tombstone was not resurrected
            val tombLocal = store.allTracks().first { it.id == "tomb-local" }
            assertTrue(tombLocal.deletedAt > 0L)

            // Verify downloaded track saved to unique file without overwriting collidingFile
            assertEquals("DO_NOT_OVERWRITE", collidingFile.readText())
            val downloaded = store.allTracks().first { it.id == "remote-down" }
            assertNotEquals(collidingFile.canonicalPath, File(downloaded.audioPath).canonicalPath)
            assertEquals("DOWNLOADED_M4A", File(downloaded.audioPath).readText())
            assertNotNull(downloaded.artworkPath)
            assertEquals("JPEG_BYTES", File(downloaded.artworkPath!!).readText())
            assertEquals(7L, downloaded.favoriteRevision)
            assertEquals(2L, downloaded.metadataRevision)
            assertTrue(downloaded.isFavorite)
        }
    }

    @Test
    fun sync_sharedTrackPatchesExactJsonHandles409AndCasFailure() {
        val audioDir = tempFolder.newFolder("audio")
        val artDir = tempFolder.newFolder("art")

        val tLegacy = Track(
            id = "shared-legacy",
            title = "Phone Legacy Title",
            artist = "Phone Artist",
            source = TrackSource.LOCAL,
            audioPath = createLocalAudio(audioDir, "shared-legacy.m4a").absolutePath,
            isFavorite = true,
            favoriteRevision = 0L,
            metadataRevision = 0L
        )
        val tConflict409 = Track(
            id = "shared-409",
            title = "Phone 409",
            artist = "Artist",
            source = TrackSource.LOCAL,
            audioPath = createLocalAudio(audioDir, "shared-409.m4a").absolutePath,
            isFavorite = true,
            favoriteRevision = 2L,
            metadataRevision = 1L
        )
        val tCasRace = Track(
            id = "shared-cas",
            title = "Before Race",
            artist = "Artist",
            source = TrackSource.LOCAL,
            audioPath = createLocalAudio(audioDir, "shared-cas.m4a").absolutePath,
            isFavorite = false,
            favoriteRevision = 1L,
            metadataRevision = 1L
        )

        lateinit var store: FakeSyncTrackStore
        store = FakeSyncTrackStore(
            audioDir = audioDir,
            artworkDir = artDir,
            initial = listOf(tLegacy, tConflict409, tCasRace),
            onBeforeMergeSynced = { expected ->
                if (expected.id == "shared-cas") {
                    // Simulate concurrent user edit before CAS commits
                    store.mutateDirectly("shared-cas") {
                        it.copy(isFavorite = true, favoriteRevision = 99L)
                    }
                }
            }
        )
        val engine = PulseSyncEngine(store)

        withTestServer({ exchange, req ->
            when {
                req.method == "GET" && req.path == "/api/tracks" -> {
                    val resp = RemoteTracksResponse(
                        syncVersion = 2,
                        tracks = listOf(
                            RemoteTrackDto(
                                id = "shared-legacy",
                                title = "PC Legacy Title",
                                artist = "PC Artist",
                                isFavorite = false,
                                favoriteRevision = 0L,
                                metadataRevision = 0L
                            ),
                            RemoteTrackDto(
                                id = "shared-409",
                                title = "PC 409",
                                artist = "Artist",
                                isFavorite = false,
                                favoriteRevision = 1L,
                                metadataRevision = 1L
                            ),
                            RemoteTrackDto(
                                id = "shared-cas",
                                title = "Remote Newer Meta",
                                artist = "Remote Artist",
                                isFavorite = true,
                                favoriteRevision = 3L,
                                metadataRevision = 4L
                            )
                        )
                    )
                    sendJson(exchange, 200, json.encodeToString(resp))
                }
                req.method == "PATCH" && req.path == "/api/tracks/shared-legacy/sync" -> {
                    sendJson(exchange, 200, """{"ok":true}""")
                }
                req.method == "PATCH" && req.path == "/api/tracks/shared-409/sync" -> {
                    sendJson(exchange, 409, """{"error":"revision conflict"}""")
                }
                else -> sendJson(exchange, 404, """{"error":"not found"}""")
            }
        }) { baseUrl, requests ->
            val report = engine.sync(baseUrl, "tok-shared").getOrThrow()

            // shared-legacy succeeded (1 patched remote + 1 merged local)
            assertEquals(1, report.patchedRemote)
            assertEquals(1, report.mergedLocal)
            // shared-409 returned 409 and shared-cas failed CAS mergeSynced -> both reported
            assertTrue(report.hasIssues)
            assertTrue(report.conflicts.size + report.errors.size >= 2)

            // Inspect exact PATCH JSON for shared-legacy
            val legacyPatch = requests.first { it.method == "PATCH" && it.path == "/api/tracks/shared-legacy/sync" }
            val patchObj = json.parseToJsonElement(legacyPatch.bodyText).jsonObject
            assertEquals(0L, patchObj["expectedFavoriteRevision"]?.jsonPrimitive?.long)
            assertEquals(0L, patchObj["expectedMetadataRevision"]?.jsonPrimitive?.long)
            assertEquals(true, patchObj["isFavorite"]?.jsonPrimitive?.boolean)
            assertEquals(1L, patchObj["favoriteRevision"]?.jsonPrimitive?.long)
            // Metadata tie preserves PC title/artist in PATCH and Phone title/artist locally
            assertEquals("PC Legacy Title", patchObj["title"]?.jsonPrimitive?.content)
            assertEquals("PC Artist", patchObj["artist"]?.jsonPrimitive?.content)
            assertEquals(0L, patchObj["metadataRevision"]?.jsonPrimitive?.long)

            val mergedLegacy = store.allTracks().first { it.id == "shared-legacy" }
            assertTrue(mergedLegacy.isFavorite)
            assertEquals(1L, mergedLegacy.favoriteRevision)
            assertEquals("Phone Legacy Title", mergedLegacy.title)

            // Concurrent local edit on shared-cas must NOT be clobbered
            val raced = store.allTracks().first { it.id == "shared-cas" }
            assertEquals(99L, raced.favoriteRevision)
            assertEquals("Before Race", raced.title)
        }
    }

    @Test
    fun sync_avoidsDuplicateByNonblankOriginalUrlWithoutLosingFavoriteAndReportsConflict() {
        val audioDir = tempFolder.newFolder("audio")
        val artDir = tempFolder.newFolder("art")

        val localUnfav = Track(
            id = "phone-dup-1",
            title = "Song One",
            artist = "A",
            source = TrackSource.YOUTUBE_MUSIC,
            audioPath = createLocalAudio(audioDir, "phone-dup-1.m4a").absolutePath,
            isFavorite = false,
            favoriteRevision = 0L,
            originalUrl = "https://youtu.be/same1"
        )
        val localFav = Track(
            id = "phone-dup-2",
            title = "Song Two",
            artist = "B",
            source = TrackSource.YOUTUBE_MUSIC,
            audioPath = createLocalAudio(audioDir, "phone-dup-2.m4a").absolutePath,
            isFavorite = true,
            favoriteRevision = 2L,
            originalUrl = "https://youtu.be/same2"
        )
        val localBlankUrl = Track(
            id = "phone-blank",
            title = "Local Import",
            artist = "C",
            source = TrackSource.LOCAL,
            audioPath = createLocalAudio(audioDir, "phone-blank.m4a").absolutePath,
            originalUrl = "   "
        )

        val store = FakeSyncTrackStore(
            audioDir = audioDir,
            artworkDir = artDir,
            initial = listOf(localUnfav, localFav, localBlankUrl)
        )
        val engine = PulseSyncEngine(store)

        withTestServer({ exchange, req ->
            when {
                req.method == "GET" && req.path == "/api/tracks" -> {
                    val resp = RemoteTracksResponse(
                        syncVersion = 2,
                        tracks = listOf(
                            RemoteTrackDto(
                                id = "pc-dup-1",
                                title = "Song One PC",
                                artist = "A",
                                isFavorite = true,
                                favoriteRevision = 1L,
                                originalUrl = "https://youtu.be/same1"
                            ),
                            RemoteTrackDto(
                                id = "pc-dup-2",
                                title = "Song Two PC",
                                artist = "B",
                                isFavorite = false,
                                favoriteRevision = 1L,
                                metadataRevision = 3L,
                                originalUrl = "https://youtu.be/same2"
                            ),
                            RemoteTrackDto(
                                id = "pc-blank",
                                title = "PC Import",
                                artist = "D",
                                originalUrl = ""
                            )
                        )
                    )
                    sendJson(exchange, 200, json.encodeToString(resp))
                }
                req.method == "PATCH" && req.path == "/api/tracks/pc-dup-2/sync" -> {
                    sendJson(exchange, 200, """{"ok":true}""")
                }
                req.method == "POST" && req.path == "/api/sync/upload" -> {
                    sendJson(exchange, 200, """{"status":"uploaded"}""")
                }
                req.method == "GET" && req.path == "/api/tracks/pc-blank/audio" -> {
                    sendBytes(exchange, 200, "audio/mp4", "BLANK_AUDIO".toByteArray())
                }
                else -> sendJson(exchange, 404, """{"error":"unexpected ${req.method} ${req.path}"}""")
            }
        }) { baseUrl, requests ->
            val report = engine.sync(baseUrl, "tok-dup").getOrThrow()

            // Blank originalUrl tracks still upload and download normally
            assertEquals(1, report.uploaded)
            assertEquals(1, report.downloaded)
            assertEquals(2, report.conflicts.size)
            assertTrue(report.errors.isEmpty())

            // Duplicate IDs were neither uploaded nor downloaded
            assertFalse(store.allTracks().any { it.id == "pc-dup-1" })
            assertFalse(store.allTracks().any { it.id == "pc-dup-2" })
            val uploadRequests = requests.filter { it.method == "POST" && it.path == "/api/sync/upload" }
            assertEquals(1, uploadRequests.size)
            val uploadedId = json.parseToJsonElement(extractMultipartMetaJson(uploadRequests[0].bodyText))
                .jsonObject["id"]?.jsonPrimitive?.content
            assertEquals("phone-blank", uploadedId)

            // Favorite from pc-dup-1 was preserved onto phone-dup-1
            val updatedLocal1 = store.allTracks().first { it.id == "phone-dup-1" }
            assertTrue(updatedLocal1.isFavorite)
            assertEquals(2L, updatedLocal1.favoriteRevision)

            // Favorite from phone-dup-2 was patched onto pc-dup-2 without losing metadata
            val patchDup2 = requests.first { it.method == "PATCH" && it.path == "/api/tracks/pc-dup-2/sync" }
            val patchObj = json.parseToJsonElement(patchDup2.bodyText).jsonObject
            assertEquals(1L, patchObj["expectedFavoriteRevision"]?.jsonPrimitive?.long)
            assertEquals(3L, patchObj["expectedMetadataRevision"]?.jsonPrimitive?.long)
            assertEquals(true, patchObj["isFavorite"]?.jsonPrimitive?.boolean)
            assertEquals(3L, patchObj["favoriteRevision"]?.jsonPrimitive?.long)
            assertEquals("Song Two PC", patchObj["title"]?.jsonPrimitive?.content)
            assertEquals(3L, patchObj["metadataRevision"]?.jsonPrimitive?.long)
        }
    }

    @Test
    fun sync_cleansUpDownloadedFilesWhenAddTrackRejectsSameId() {
        val audioDir = tempFolder.newFolder("audio")
        val artDir = tempFolder.newFolder("art")
        val existingLocalFile = createLocalAudio(audioDir, "race-id.m4a", "EXISTING_LOCAL")

        lateinit var store: FakeSyncTrackStore
        store = FakeSyncTrackStore(
            audioDir = audioDir,
            artworkDir = artDir,
            initial = emptyList(),
            onBeforeAddTrack = { incoming ->
                // Simulate concurrent local insertion of same ID before addTrack runs
                store.seedDirectly(
                    Track(
                        id = incoming.id,
                        title = "Concurrent Local",
                        artist = "Local",
                        source = TrackSource.LOCAL,
                        audioPath = existingLocalFile.absolutePath
                    )
                )
            }
        )
        val engine = PulseSyncEngine(store)

        withTestServer({ exchange, req ->
            when {
                req.method == "GET" && req.path == "/api/tracks" -> {
                    sendJson(
                        exchange,
                        200,
                        json.encodeToString(
                            RemoteTracksResponse(
                                syncVersion = 2,
                                tracks = listOf(
                                    RemoteTrackDto(
                                        id = "race-id",
                                        title = "Remote Copy",
                                        artist = "PC",
                                        hasArtwork = true
                                    )
                                )
                            )
                        )
                    )
                }
                req.method == "GET" && req.path == "/api/tracks/race-id/audio" -> {
                    sendBytes(exchange, 200, "audio/mp4", "REMOTE_AUDIO".toByteArray())
                }
                req.method == "GET" && req.path == "/api/tracks/race-id/artwork" -> {
                    sendBytes(exchange, 200, "image/jpeg", "REMOTE_ART".toByteArray())
                }
                else -> sendJson(exchange, 404, "{}")
            }
        }) { baseUrl, _ ->
            val report = engine.sync(baseUrl, "tok-race").getOrThrow()

            assertEquals(0, report.downloaded)
            assertTrue(report.hasIssues)
            // Existing local file untouched; newly downloaded duplicate file cleaned up
            assertEquals("EXISTING_LOCAL", existingLocalFile.readText())
            assertEquals(listOf("race-id.m4a"), audioDir.listFiles()?.map { it.name }.orEmpty())
            assertTrue(artDir.listFiles()?.isEmpty() ?: true)
        }
    }

    @Test
    fun sync_preventsOverlappingSyncCalls() {
        val store = FakeSyncTrackStore(tempFolder.newFolder("audio"), tempFolder.newFolder("art"))
        val engine = PulseSyncEngine(store)
        val enteredHandler = CountDownLatch(1)
        val releaseHandler = CountDownLatch(1)

        withTestServer({ exchange, _ ->
            enteredHandler.countDown()
            releaseHandler.await(5, TimeUnit.SECONDS)
            sendJson(exchange, 200, json.encodeToString(RemoteTracksResponse(syncVersion = 2, tracks = emptyList())))
        }) { baseUrl, requests ->
            val first = async(Dispatchers.IO) { engine.sync(baseUrl, "tok-overlap") }
            assertTrue(enteredHandler.await(5, TimeUnit.SECONDS))

            val secondResult = engine.sync(baseUrl, "tok-overlap")
            assertTrue(secondResult.isFailure)
            assertTrue(secondResult.exceptionOrNull() is PulseSyncEngine.SyncAlreadyInProgressException)

            releaseHandler.countDown()
            val firstResult = first.await()
            assertTrue(firstResult.isSuccess)
            assertEquals(1, requests.size)
        }
    }

    @Test
    fun sync_reportsPartialErrorsWhileCompletingHealthyTracks() {
        val audioDir = tempFolder.newFolder("audio")
        val artDir = tempFolder.newFolder("art")

        val goodLocalFile = createLocalAudio(audioDir, "good-up.m4a", "GOOD_UPLOAD")
        val goodLocal = Track(
            id = "good-up",
            title = "Good Upload",
            artist = "A",
            source = TrackSource.LOCAL,
            audioPath = goodLocalFile.absolutePath,
            favoriteRevision = 1L,
            metadataRevision = 2L
        )
        val missingFileLocal = Track(
            id = "missing-up",
            title = "Missing Audio",
            artist = "B",
            source = TrackSource.LOCAL,
            audioPath = File(audioDir, "does-not-exist.m4a").absolutePath
        )

        val store = FakeSyncTrackStore(
            audioDir = audioDir,
            artworkDir = artDir,
            initial = listOf(goodLocal, missingFileLocal)
        )
        val engine = PulseSyncEngine(store)

        withTestServer({ exchange, req ->
            when {
                req.method == "GET" && req.path == "/api/tracks" -> {
                    val resp = RemoteTracksResponse(
                        syncVersion = 2,
                        tracks = listOf(
                            RemoteTrackDto(id = "good-down", title = "Good Download", artist = "C"),
                            RemoteTrackDto(id = "broken-down", title = "Broken Download", artist = "D")
                        )
                    )
                    sendJson(exchange, 200, json.encodeToString(resp))
                }
                req.method == "POST" && req.path == "/api/sync/upload" -> {
                    sendJson(exchange, 200, """{"status":"uploaded"}""")
                }
                req.method == "GET" && req.path == "/api/tracks/good-down/audio" -> {
                    sendBytes(exchange, 200, "audio/mp4", "GOOD_DOWNLOAD".toByteArray())
                }
                req.method == "GET" && req.path == "/api/tracks/broken-down/audio" -> {
                    sendJson(exchange, 500, """{"error":"disk error"}""")
                }
                else -> sendJson(exchange, 404, "{}")
            }
        }) { baseUrl, _ ->
            val report = engine.sync(baseUrl, "tok-partial").getOrThrow()

            assertEquals(1, report.uploaded)
            assertEquals(1, report.downloaded)
            assertEquals(2, report.errors.size)
            assertTrue(report.hasIssues)
            assertTrue(store.allTracks().any { it.id == "good-down" })
            assertFalse(store.allTracks().any { it.id == "broken-down" })
        }
    }
}

