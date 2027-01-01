package com.pulse.player.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class TrackRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createEnv(clock: () -> Long = { System.currentTimeMillis() }): Pair<File, File> {
        val filesDir = tempFolder.newFolder("files_" + System.nanoTime())
        val externalMusicDir = tempFolder.newFolder("music_" + System.nanoTime())
        return filesDir to externalMusicDir
    }

    private fun createRepo(
        filesDir: File,
        externalMusicDir: File? = null,
        nowMillis: () -> Long = { System.currentTimeMillis() },
        fileSyncer: (File) -> Unit = { TrackStorage.syncFile(it) }
    ): TrackRepository {
        return TrackRepository(
            filesDir = filesDir,
            externalMusicDir = externalMusicDir,
            nowMillis = nowMillis,
            fileSyncer = fileSyncer
        )
    }

    private fun makeMediaFiles(repo: TrackRepository, id: String): Pair<File, File> {
        val audio = File(repo.audioDir, "$id.m4a").apply { writeText("audio-$id") }
        val art = File(repo.artworkDir, "$id.jpg").apply { writeText("art-$id") }
        return audio to art
    }

    private fun sampleTrack(
        id: String,
        audioPath: String,
        artworkPath: String? = null,
        title: String = "Title $id",
        artist: String = "Artist $id",
        addedAt: Long = 1_000L,
        isFavorite: Boolean = false,
        favoriteRevision: Long = 0L,
        metadataRevision: Long = 0L,
        deletedAt: Long = 0L
    ): Track = Track(
        id = id,
        title = title,
        artist = artist,
        source = TrackSource.YOUTUBE_MUSIC,
        audioPath = audioPath,
        artworkPath = artworkPath,
        durationMs = 180_000L,
        addedAt = addedAt,
        isFavorite = isFavorite,
        originalUrl = "https://example.com/$id",
        favoriteRevision = favoriteRevision,
        metadataRevision = metadataRevision,
        deletedAt = deletedAt
    )

    @Test
    fun trackDefaultFieldsAndLegacyFavoritesPreservedWithoutPruningMissingMedia() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        val missingAudioPath = File(File(musicDir, "PulseTracks"), "legacy1.m4a").absolutePath
        val existingDir = File(musicDir, "PulseTracks").apply { mkdirs() }
        val existingAudio = File(existingDir, "legacy2.m4a").apply { writeText("audio2") }

        val legacyJson = """
            [
              {
                "id": "legacy1",
                "title": "Legacy Favorite Missing Audio",
                "artist": "Artist 1",
                "source": "SPOTIFY",
                "audioPath": ${kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.serializer(), missingAudioPath)},
                "artworkPath": null,
                "durationMs": 210000,
                "addedAt": 5000,
                "isFavorite": true,
                "originalUrl": "https://open.spotify.com/track/1"
              },
              {
                "id": "legacy2",
                "title": "Legacy Normal",
                "artist": "Artist 2",
                "source": "LOCAL",
                "audioPath": ${kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.serializer(), existingAudio.absolutePath)},
                "durationMs": 120000,
                "addedAt": 4000,
                "isFavorite": false
              }
            ]
        """.trimIndent()

        val indexFile = File(filesDir, "pulse_tracks.json")
        indexFile.writeText(legacyJson)

        val repo = createRepo(filesDir, musicDir)

        // Both tracks loaded (no pruning of missing audio files!)
        assertEquals(2, repo.tracks.value.size)
        assertEquals(2, repo.allTracks.value.size)

        val t1 = repo.tracks.value.first { it.id == "legacy1" }
        assertTrue(t1.isFavorite)
        assertEquals(0L, t1.favoriteRevision)
        assertEquals(0L, t1.metadataRevision)
        assertEquals(0L, t1.deletedAt)
        assertEquals(missingAudioPath, t1.audioPath)

        // Immutable pre-upgrade snapshot created once and preserves exact legacy bytes
        val preUpgrade = File(filesDir, TrackStorage.PRE_UPGRADE_SNAPSHOT_NAME)
        assertTrue("Pre-upgrade snapshot should exist", preUpgrade.exists())
        assertEquals(legacyJson, preUpgrade.readText())

        // Mutate repository and restart: pre-upgrade snapshot must remain immutable
        repo.toggleFavorite("legacy2")
        assertEquals(legacyJson, preUpgrade.readText())

        val restarted = createRepo(filesDir, musicDir)
        assertEquals(legacyJson, preUpgrade.readText())
        val restartedT2 = restarted.tracks.value.first { it.id == "legacy2" }
        assertTrue(restartedT2.isFavorite)
        assertEquals(1L, restartedT2.favoriteRevision)
        // Missing media track is still present after mutation and restart
        assertTrue(restarted.tracks.value.any { it.id == "legacy1" && it.isFavorite })
    }

    @Test
    fun pathsMatchLegacyLayoutAndJsonRemainsTopLevelArray() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        val repo = createRepo(filesDir, musicDir)

        assertEquals(File(musicDir, "PulseTracks"), repo.audioDir)
        assertEquals(File(filesDir, "artworks"), repo.artworkDir)

        val (audio, art) = makeMediaFiles(repo, "t1")
        repo.addTrack(sampleTrack("t1", audio.absolutePath, art.absolutePath, addedAt = 1000L))

        val indexFile = File(filesDir, "pulse_tracks.json")
        assertTrue(indexFile.exists())
        val raw = indexFile.readText().trim()
        assertTrue("pulse_tracks.json must remain a JSON array", raw.startsWith("[") && raw.endsWith("]"))
        assertEquals(audio.length() + art.length(), repo.getTotalStorageBytes())
    }

    @Test
    fun addTrackForbidsDuplicateIdEvenIfSoftDeleted() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        var now = 10_000L
        val repo = createRepo(filesDir, musicDir, nowMillis = { now })

        val (audio, art) = makeMediaFiles(repo, "dup")
        val track = sampleTrack("dup", audio.absolutePath, art.absolutePath, title = "Original")
        repo.addTrack(track)

        // Duplicate while active -> forbidden
        val dupAttempt1 = runCatching {
            repo.addTrack(track.copy(title = "Overwrite Active"))
        }
        assertTrue(dupAttempt1.isFailure)
        assertTrue(dupAttempt1.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Original", repo.tracks.value.single().title)

        // Soft-delete, then duplicate -> still forbidden because tombstone owns ID
        now = 20_000L
        repo.deleteTrack("dup")
        assertTrue(repo.tracks.value.isEmpty())
        assertEquals(1, repo.allTracks.value.size)

        val dupAttempt2 = runCatching {
            repo.addTrack(track.copy(title = "Overwrite Tombstone"))
        }
        assertTrue(dupAttempt2.isFailure)
        assertEquals("Original", repo.allTracks.value.single().title)
        assertEquals(20_000L, repo.allTracks.value.single().deletedAt)
    }

    @Test
    fun softDeleteAndRestoreRetainMediaFilesAndFavoritesAcrossRestart() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        var now = 50_000L
        val repo = createRepo(filesDir, musicDir, nowMillis = { now })

        val (audio, art) = makeMediaFiles(repo, "song1")
        repo.addTrack(
            sampleTrack(
                id = "song1",
                audioPath = audio.absolutePath,
                artworkPath = art.absolutePath,
                addedAt = 12_345L,
                isFavorite = false
            )
        )
        repo.toggleFavorite("song1")
        assertEquals(1L, repo.tracks.value.single().favoriteRevision)
        assertTrue(repo.tracks.value.single().isFavorite)

        // Soft delete
        now = 60_000L
        repo.deleteTrack("song1")

        // Excluded from tracks, included in allTracks as tombstone, files retained on disk!
        assertTrue(repo.tracks.value.isEmpty())
        val tombstone = repo.allTracks.value.single()
        assertEquals(60_000L, tombstone.deletedAt)
        assertTrue(tombstone.isFavorite)
        assertEquals(1L, tombstone.favoriteRevision)
        assertTrue("Audio file must be retained on soft delete", audio.exists())
        assertTrue("Artwork file must be retained on soft delete", art.exists())

        // Restart while deleted: tombstone persists, tracks still empty
        val restartedDeleted = createRepo(filesDir, musicDir, nowMillis = { now })
        assertTrue(restartedDeleted.tracks.value.isEmpty())
        assertEquals(60_000L, restartedDeleted.allTracks.value.single().deletedAt)

        // Restore track: clears deletedAt, retains favorites, revisions, and media files
        restartedDeleted.restoreTrack("song1")
        val restored = restartedDeleted.tracks.value.single()
        assertEquals(0L, restored.deletedAt)
        assertTrue(restored.isFavorite)
        assertEquals(1L, restored.favoriteRevision)
        assertEquals(audio.absolutePath, restored.audioPath)
        assertEquals(art.absolutePath, restored.artworkPath)
        assertTrue(audio.exists())
        assertTrue(art.exists())

        // Restart after restore
        val restartedRestored = createRepo(filesDir, musicDir, nowMillis = { now })
        val afterRestart = restartedRestored.tracks.value.single()
        assertEquals(0L, afterRestart.deletedAt)
        assertTrue(afterRestart.isFavorite)
        assertEquals(1L, afterRestart.favoriteRevision)
    }

    @Test
    fun toggleFavoriteIncrementsFavoriteRevisionMonotonically() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        val repo = createRepo(filesDir, musicDir)
        val (audio, _) = makeMediaFiles(repo, "fav1")
        repo.addTrack(sampleTrack("fav1", audio.absolutePath, isFavorite = false, favoriteRevision = 0L))

        repo.toggleFavorite("fav1")
        var current = repo.tracks.value.single()
        assertTrue(current.isFavorite)
        assertEquals(1L, current.favoriteRevision)

        repo.toggleFavorite("fav1")
        current = repo.tracks.value.single()
        assertFalse(current.isFavorite)
        assertEquals(2L, current.favoriteRevision)

        repo.toggleFavorite("fav1")
        current = repo.tracks.value.single()
        assertTrue(current.isFavorite)
        assertEquals(3L, current.favoriteRevision)
    }

    @Test
    fun mergeSyncedCompareAndSetEnforcesImmutabilityOfPathsAndDeletedAt() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        var now = 90_000L
        val repo = createRepo(filesDir, musicDir, nowMillis = { now })
        val (audio, art) = makeMediaFiles(repo, "sync1")

        val initial = sampleTrack(
            id = "sync1",
            audioPath = audio.absolutePath,
            artworkPath = art.absolutePath,
            title = "Initial Title",
            artist = "Initial Artist",
            isFavorite = false,
            favoriteRevision = 1L,
            metadataRevision = 1L,
            deletedAt = 0L
        )
        repo.addTrack(initial)

        // Stale expected state fails CAS
        val staleExpected = initial.copy(favoriteRevision = 0L)
        val attempted = initial.copy(
            title = "Remote Title",
            isFavorite = true,
            favoriteRevision = 2L,
            metadataRevision = 2L
        )
        assertFalse(repo.mergeSynced(staleExpected, attempted))
        assertEquals(initial, repo.allTracks.value.single())

        // Valid expected state succeeds, BUT attempts to alter audioPath, artworkPath, or deletedAt are ignored/clamped!
        val maliciousMerged = initial.copy(
            title = "Synced Title",
            artist = "Synced Artist",
            audioPath = "/hacked/other.m4a",
            artworkPath = "/hacked/other.jpg",
            isFavorite = true,
            favoriteRevision = 5L,
            metadataRevision = 3L,
            deletedAt = 999_999L
        )
        assertTrue(repo.mergeSynced(initial, maliciousMerged))

        val updated = repo.allTracks.value.single()
        assertEquals("Synced Title", updated.title)
        assertEquals("Synced Artist", updated.artist)
        assertTrue(updated.isFavorite)
        assertEquals(5L, updated.favoriteRevision)
        assertEquals(3L, updated.metadataRevision)
        // Paths and deletedAt MUST NOT change
        assertEquals(audio.absolutePath, updated.audioPath)
        assertEquals(art.absolutePath, updated.artworkPath)
        assertEquals(0L, updated.deletedAt)

        // Now soft-delete locally, verify mergeSynced on tombstone also never clears/changes deletedAt or paths
        now = 95_000L
        repo.deleteTrack("sync1")
        val deletedSnap = repo.allTracks.value.single()
        assertEquals(95_000L, deletedSnap.deletedAt)

        val mergedOnTombstone = deletedSnap.copy(
            isFavorite = false,
            favoriteRevision = 6L,
            audioPath = "/wrong/path.m4a",
            artworkPath = null,
            deletedAt = 0L
        )
        assertTrue(repo.mergeSynced(deletedSnap, mergedOnTombstone))
        val afterTombstoneMerge = repo.allTracks.value.single()
        assertFalse(afterTombstoneMerge.isFavorite)
        assertEquals(6L, afterTombstoneMerge.favoriteRevision)
        assertEquals(audio.absolutePath, afterTombstoneMerge.audioPath)
        assertEquals(art.absolutePath, afterTombstoneMerge.artworkPath)
        assertEquals(95_000L, afterTombstoneMerge.deletedAt)
        assertTrue(repo.tracks.value.isEmpty())
    }

    @Test
    fun verifiedBackupCreatedAndCorruptedPrimaryNeverOverwrittenAndSurfacesErrors() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        val indexFile = File(filesDir, "pulse_tracks.json")
        val backupFile = File(filesDir, TrackStorage.BACKUP_FILE_NAME)

        // 1. Normal lifecycle creates verified previous backup on second write
        val repo = createRepo(filesDir, musicDir)
        val (audio1, _) = makeMediaFiles(repo, "b1")
        val (audio2, _) = makeMediaFiles(repo, "b2")
        repo.addTrack(sampleTrack("b1", audio1.absolutePath))
        val firstValidJson = indexFile.readText()

        repo.addTrack(sampleTrack("b2", audio2.absolutePath))
        assertTrue("Verified backup must exist after update", backupFile.exists())
        assertEquals(firstValidJson, backupFile.readText())

        // 2. Simulate damaged/corrupted primary pulse_tracks.json before restart
        val damagedBytes = "{corrupted_json_payload_do_not_lose!!!"
        indexFile.writeText(damagedBytes)

        // Constructing TrackRepository or reading must surface the corruption error and NEVER overwrite damaged file
        val corruptRepoResult = runCatching {
            createRepo(filesDir, musicDir)
        }
        // Whether surfaced via exception or error state, let's check both possibilities:
        // Wait: TrackRepository(Context) is called in PulseViewModel init, or does it surface via lastError / throw on mutation?
        // Let's assert damaged file is untouched AND mutations fail with surfaced exception without overwriting damaged data!
        assertEquals(damagedBytes, indexFile.readText())
        assertEquals(firstValidJson, backupFile.readText())

        if (corruptRepoResult.isSuccess) {
            val damagedRepo = corruptRepoResult.getOrThrow()
            assertNotNull("Corruption error must be surfaced", damagedRepo.storageError.value)
            val writeAttempt = runCatching {
                damagedRepo.addTrack(sampleTrack("b3", audio1.absolutePath))
            }
            assertTrue("Mutating damaged storage must surface an error", writeAttempt.isFailure)
            val toggleAttempt = runCatching {
                damagedRepo.toggleFavorite("b1")
            }
            assertTrue("Toggling on damaged storage must surface an error", toggleAttempt.isFailure)
        } else {
            assertNotNull(corruptRepoResult.exceptionOrNull())
        }

        // Crucial invariant: damaged primary file and previous valid backup are STILL 100% intact!
        assertEquals(damagedBytes, indexFile.readText())
        assertEquals(firstValidJson, backupFile.readText())
    }

    @Test
    fun failedWriteOrSyncNeverOverwritesPrimaryOrBackupAndSurfacesError() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        var failSync = false
        val repo = createRepo(
            filesDir = filesDir,
            externalMusicDir = musicDir,
            fileSyncer = { file ->
                if (failSync) throw IOException("Simulated fsync disk failure on ${file.name}")
                TrackStorage.syncFile(file)
            }
        )

        val (audio1, _) = makeMediaFiles(repo, "ok1")
        repo.addTrack(sampleTrack("ok1", audio1.absolutePath))
        val indexFile = File(filesDir, "pulse_tracks.json")
        val savedJson = indexFile.readText()

        // Inject sync failure
        failSync = true
        val (audio2, _) = makeMediaFiles(repo, "fail2")
        val err = runCatching {
            repo.addTrack(sampleTrack("fail2", audio2.absolutePath))
        }
        assertTrue("Disk failure must surface exception", err.isFailure)
        assertTrue(err.exceptionOrNull() is IOException)

        // Primary file untouched, in-memory state consistent with disk, no leftover temp files
        assertEquals(savedJson, indexFile.readText())
        assertEquals(listOf("ok1"), repo.allTracks.value.map { it.id })
        val tempFiles = filesDir.listFiles()?.filter { it.name.endsWith(".tmp") }.orEmpty()
        assertTrue("Temp files should be cleaned up on failure", tempFiles.isEmpty())
    }

    @Test
    fun concurrentActionsAreSerializedWithoutLostUpdates() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        val repo = createRepo(filesDir, musicDir)

        val count = 25
        val tracks = (1..count).map { i ->
            val id = "concurrent_$i"
            val (audio, _) = makeMediaFiles(repo, id)
            sampleTrack(id, audio.absolutePath, addedAt = i * 100L)
        }

        // Concurrently add 25 tracks
        coroutineScope {
            tracks.map { t ->
                async { repo.addTrack(t) }
            }.awaitAll()
        }

        assertEquals(count, repo.tracks.value.size)
        assertEquals(count, repo.allTracks.value.size)

        // Concurrently toggle favorites, soft-delete evens, and CAS-merge odds
        coroutineScope {
            val jobs = (1..count).flatMap { i ->
                val id = "concurrent_$i"
                if (i % 2 == 0) {
                    listOf(
                        async { repo.toggleFavorite(id) },
                        async { repo.deleteTrack(id) }
                    )
                } else {
                    listOf(
                        async { repo.toggleFavorite(id) },
                        async { repo.toggleFavorite(id) }
                    )
                }
            }
            jobs.awaitAll()
        }

        // Evens (12 tracks) are deleted, odds (13 tracks) are active and toggled twice (favoriteRevision == 2, isFavorite == false)
        assertEquals(13, repo.tracks.value.size)
        assertEquals(count, repo.allTracks.value.size)

        for (i in 1..count) {
            val id = "concurrent_$i"
            val t = repo.allTracks.value.first { it.id == id }
            if (i % 2 == 0) {
                assertTrue(t.deletedAt > 0L)
                assertEquals(1L, t.favoriteRevision)
                assertTrue(t.isFavorite)
            } else {
                assertEquals(0L, t.deletedAt)
                assertEquals(2L, t.favoriteRevision)
                assertFalse(t.isFavorite)
            }
        }

        // Verify persisted disk state matches in-memory state after restart
        val restarted = createRepo(filesDir, musicDir)
        assertEquals(repo.allTracks.value, restarted.allTracks.value)
        assertEquals(repo.tracks.value, restarted.tracks.value)
    }

    @Test
    fun damagedBackupIsNeverOverwrittenWhenPrimaryChanges() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        val indexFile = File(filesDir, "pulse_tracks.json")
        val backupFile = File(filesDir, TrackStorage.BACKUP_FILE_NAME)

        val repo = createRepo(filesDir, musicDir)
        val (audio1, _) = makeMediaFiles(repo, "k1")
        val (audio2, _) = makeMediaFiles(repo, "k2")
        repo.addTrack(sampleTrack("k1", audio1.absolutePath))

        // Corrupt existing backup file externally
        val damagedBackup = "[[corrupted_backup_do_not_clobber"
        backupFile.writeText(damagedBackup)

        val result = runCatching {
            repo.addTrack(sampleTrack("k2", audio2.absolutePath))
        }
        assertTrue("Refuse to overwrite damaged backup data and surface error", result.isFailure)
        assertEquals(damagedBackup, backupFile.readText())
        assertTrue(indexFile.readText().contains("k1"))
    }

    @Test
    fun editMetadataUpdatesTextIncrementsRevisionAndPersistsAcrossRestart() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        val repo = createRepo(filesDir, musicDir)
        val (audio, art) = makeMediaFiles(repo, "edit1")
        val initial = sampleTrack(
            id = "edit1",
            audioPath = audio.absolutePath,
            artworkPath = art.absolutePath,
            title = "Original Title",
            artist = "Original Artist",
            addedAt = 5_000L,
            isFavorite = true,
            favoriteRevision = 3L,
            metadataRevision = 2L
        )
        repo.addTrack(initial)

        val result = repo.updateTrackMetadata(
            expected = initial,
            title = "  New Title  ",
            artist = "  New Artist  ",
            artworkPath = art.absolutePath
        )

        assertTrue(result is UpdateTrackResult.Updated)
        val updated = (result as UpdateTrackResult.Updated).track
        assertEquals("New Title", updated.title)
        assertEquals("New Artist", updated.artist)
        assertEquals(3L, updated.metadataRevision)
        assertEquals(initial.id, updated.id)
        assertEquals(initial.source, updated.source)
        assertEquals(initial.audioPath, updated.audioPath)
        assertEquals(initial.artworkPath, updated.artworkPath)
        assertEquals(initial.durationMs, updated.durationMs)
        assertEquals(initial.addedAt, updated.addedAt)
        assertEquals(initial.isFavorite, updated.isFavorite)
        assertEquals(initial.favoriteRevision, updated.favoriteRevision)
        assertEquals(initial.originalUrl, updated.originalUrl)
        assertEquals(0L, updated.deletedAt)
        assertEquals("audio-edit1", audio.readText())

        // Verify persistence after restart
        val restarted = createRepo(filesDir, musicDir)
        assertEquals(updated, restarted.tracks.value.single())

        // Blank title rejected without mutating state
        val blankErr = runCatching {
            restarted.updateTrackMetadata(expected = updated, title = "   ", artist = "Artist")
        }
        assertTrue(blankErr.isFailure)
        assertTrue(blankErr.exceptionOrNull() is IllegalArgumentException)
        assertEquals(updated, restarted.tracks.value.single())

        // Optional empty artist allowed and bumps metadataRevision
        val emptyArtistResult = restarted.updateTrackMetadata(
            expected = updated,
            title = "New Title",
            artist = "   ",
            artworkPath = art.absolutePath
        )
        assertTrue(emptyArtistResult is UpdateTrackResult.Updated)
        val emptyArtistTrack = (emptyArtistResult as UpdateTrackResult.Updated).track
        assertEquals("", emptyArtistTrack.artist)
        assertEquals(4L, emptyArtistTrack.metadataRevision)
    }

    @Test
    fun editMetadataPreservesConcurrentFavoriteChange() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        val repo = createRepo(filesDir, musicDir)
        val (audio, art) = makeMediaFiles(repo, "fav_edit")
        val initial = sampleTrack(
            id = "fav_edit",
            audioPath = audio.absolutePath,
            artworkPath = art.absolutePath,
            title = "Song",
            artist = "Artist",
            isFavorite = false,
            favoriteRevision = 0L,
            metadataRevision = 1L
        )
        repo.addTrack(initial)

        // Favorite toggled after dialog snapshot was captured
        repo.toggleFavorite("fav_edit")

        val result = repo.updateTrackMetadata(
            expected = initial,
            title = "Song Renamed",
            artist = "Artist",
            artworkPath = art.absolutePath
        )

        assertTrue(result is UpdateTrackResult.Updated)
        val updated = (result as UpdateTrackResult.Updated).track
        assertEquals("Song Renamed", updated.title)
        assertTrue(updated.isFavorite)
        assertEquals(1L, updated.favoriteRevision)
        assertEquals(2L, updated.metadataRevision)
    }

    @Test
    fun editMetadataRejectsMissingDeletedAndStaleTrack() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        var now = 10_000L
        val repo = createRepo(filesDir, musicDir, nowMillis = { now })
        val (audio, art) = makeMediaFiles(repo, "guard1")
        val initial = sampleTrack(
            id = "guard1",
            audioPath = audio.absolutePath,
            artworkPath = art.absolutePath,
            title = "Title A",
            artist = "Artist A",
            metadataRevision = 1L
        )
        repo.addTrack(initial)

        // Missing track
        val missing = sampleTrack("does_not_exist", audio.absolutePath)
        assertEquals(
            UpdateTrackResult.NotFound,
            repo.updateTrackMetadata(missing, "X", "Y")
        )

        // Stale metadata after concurrent edit
        val newerResult = repo.updateTrackMetadata(initial, "Title B", "Artist A")
        assertTrue(newerResult is UpdateTrackResult.Updated)
        assertEquals(
            UpdateTrackResult.Stale,
            repo.updateTrackMetadata(initial, "Title Stale", "Artist Stale")
        )
        assertEquals("Title B", repo.tracks.value.single().title)
        assertEquals(2L, repo.tracks.value.single().metadataRevision)

        // Deleted track
        val latest = repo.tracks.value.single()
        now = 20_000L
        repo.deleteTrack("guard1")
        assertEquals(
            UpdateTrackResult.Deleted,
            repo.updateTrackMetadata(latest, "After Delete", "Artist")
        )
        val tombstone = repo.allTracks.value.single()
        assertEquals(20_000L, tombstone.deletedAt)
        assertEquals("Title B", tombstone.title)
    }

    @Test
    fun editMetadataNoOpAndCoverOnlyDoNotBumpMetadataRevision() = runBlocking {
        val (filesDir, musicDir) = createEnv()
        val repo = createRepo(filesDir, musicDir)
        val (audio, oldArt) = makeMediaFiles(repo, "cov1")
        val newArt = File(repo.artworkDir, "cover_new.jpg").apply { writeText("new-art") }

        val initial = sampleTrack(
            id = "cov1",
            audioPath = audio.absolutePath,
            artworkPath = oldArt.absolutePath,
            title = "Same Title",
            artist = "Same Artist",
            metadataRevision = 4L
        )
        repo.addTrack(initial)

        // No-op with surrounding whitespace
        val noOpResult = repo.updateTrackMetadata(
            expected = initial,
            title = "  Same Title  ",
            artist = "  Same Artist  ",
            artworkPath = oldArt.absolutePath
        )
        assertTrue(noOpResult is UpdateTrackResult.Updated)
        assertEquals(initial, (noOpResult as UpdateTrackResult.Updated).track)
        assertEquals(4L, repo.tracks.value.single().metadataRevision)

        // Replace cover only: metadataRevision unchanged, old artwork file preserved
        val replaceResult = repo.updateTrackMetadata(
            expected = initial,
            title = "Same Title",
            artist = "Same Artist",
            artworkPath = newArt.absolutePath
        )
        assertTrue(replaceResult is UpdateTrackResult.Updated)
        val replaced = (replaceResult as UpdateTrackResult.Updated).track
        assertEquals(newArt.absolutePath, replaced.artworkPath)
        assertEquals(4L, replaced.metadataRevision)
        assertTrue("Existing artwork file must not be deleted", oldArt.exists())

        // Remove cover only: metadataRevision unchanged, files preserved, persists after restart
        val removeResult = repo.updateTrackMetadata(
            expected = replaced,
            title = "Same Title",
            artist = "Same Artist",
            artworkPath = null
        )
        assertTrue(removeResult is UpdateTrackResult.Updated)
        val removed = (removeResult as UpdateTrackResult.Updated).track
        assertNull(removed.artworkPath)
        assertEquals(4L, removed.metadataRevision)
        assertTrue(newArt.exists())
        assertTrue(oldArt.exists())

        val restarted = createRepo(filesDir, musicDir)
        assertNull(restarted.tracks.value.single().artworkPath)
        assertEquals(4L, restarted.tracks.value.single().metadataRevision)
    }
}
