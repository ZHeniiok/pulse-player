package com.pulse.player.data

import java.io.File
import kotlinx.coroutines.*
import org.junit.*
import org.junit.rules.TemporaryFolder
import org.junit.Assert.*

class RecoveryTest {
    @get:Rule val folder = TemporaryFolder()
    private fun repo() = TrackRepository(folder.root)
    private val index get() = File(folder.root, "pulse_tracks.json")
    private fun track(id:String) = Track(id, "Title", "Artist", TrackSource.LOCAL, "/missing/$id", isFavorite=true)
    @Test fun corruptPrimaryShowsReadOnlyBackup() = runBlocking {
        val db = repo()
        db.addTrack(track("a"))
        db.addTrack(track("b"))
        index.writeText("broken")
        val restored = repo()
        assertTrue(restored.tracks.value.single().isFavorite)
        assertNotNull(restored.storageError.value)
        assertTrue(runCatching { restored.toggleFavorite("a") }.isFailure)
        assertEquals("broken", index.readText())
    }
    @Test fun damagedBackupDoesNotHidePrimary() = runBlocking {
        repo().addTrack(track("a"))
        File(folder.root, "pulse_tracks.json.bak").writeText("broken")
        val restored = repo()
        assertTrue(restored.tracks.value.single().isFavorite)
        assertNotNull(restored.storageError.value)
        assertTrue(runCatching { restored.deleteTrack("a") }.isFailure)
    }
    @Test fun separateInstancesShareOneIndex() = runBlocking {
        val a = repo()
        val b = repo()
        (1..18).map { async(Dispatchers.IO) { (if (it%2==0) a else b).addTrack(track(it.toString())) } }.awaitAll()
        assertEquals(18,repo().tracks.value.count { it.isFavorite })
    }
}
