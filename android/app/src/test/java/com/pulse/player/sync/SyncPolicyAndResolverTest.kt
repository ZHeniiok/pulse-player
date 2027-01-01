package com.pulse.player.sync

import com.pulse.player.data.Track
import com.pulse.player.data.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

class SyncPolicyAndResolverTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // --- URL normalization & transport policy ---

    @Test
    fun urlPolicy_defaultsBareHostToHttpsAndTrimsSlash() {
        assertEquals("https://sync.example.com", SyncUrlPolicy.normalizeAndValidate("sync.example.com/"))
        assertEquals("https://192.168.1.100:8787", SyncUrlPolicy.normalizeAndValidate("192.168.1.100:8787"))
        assertEquals("https://music.example.org:8443/pulse", SyncUrlPolicy.normalizeAndValidate("https://music.example.org:8443/pulse///"))
    }

    @Test
    fun urlPolicy_allowsExplicitHttpOnlyForTrustedLanLegacy() {
        assertEquals("http://192.168.1.100:8787", SyncUrlPolicy.normalizeAndValidate("http://192.168.1.100:8787/"))
        assertEquals("http://10.0.0.5:8787", SyncUrlPolicy.normalizeAndValidate("http://10.0.0.5:8787"))
        assertEquals("http://172.16.0.1:8787", SyncUrlPolicy.normalizeAndValidate("http://172.16.0.1:8787"))
        assertEquals("http://172.31.255.254:8787", SyncUrlPolicy.normalizeAndValidate("http://172.31.255.254:8787"))
        assertEquals("http://127.0.0.1:8787", SyncUrlPolicy.normalizeAndValidate("http://127.0.0.1:8787"))
        assertEquals("http://localhost:8787", SyncUrlPolicy.normalizeAndValidate("http://localhost:8787"))
        assertEquals("http://my-pc.local:8787", SyncUrlPolicy.normalizeAndValidate("http://my-pc.local:8787"))
        assertEquals("http://[::1]:8787", SyncUrlPolicy.normalizeAndValidate("http://[::1]:8787"))
        assertEquals("http://[fd12:3456::1]:8787", SyncUrlPolicy.normalizeAndValidate("http://[fd12:3456::1]:8787"))
        assertEquals("http://[fe80::1]:8787", SyncUrlPolicy.normalizeAndValidate("http://[fe80::1]:8787"))
    }

    @Test
    fun urlPolicy_rejectsExplicitHttpForPublicOrUntrustedHostsAndMalformedUrls() {
        val rejected = listOf(
            "",
            "   ",
            "http://example.com",
            "http://example.com:8787",
            "http://8.8.8.8:8787",
            "http://172.15.0.1:8787",
            "http://172.32.0.1:8787",
            "http://192.167.1.1:8787",
            "http://169.254.169.254:8787",
            "http://0.0.0.0:8787",
            "http://192.168.1.100.evil.com:8787",
            "http://localhost.evil.com:8787",
            "http://.local:8787",
            "http://[2001:db8::1]:8787",
            "http://[::ffff:8.8.8.8]:8787",
            "ftp://192.168.1.100:8787",
            "http://user:pass@192.168.1.100:8787",
            "https://user:pass@example.com",
            "https://example.com?token=abc",
            "https://example.com#frag"
        )
        for (raw in rejected) {
            try {
                val res = SyncUrlPolicy.normalizeAndValidate(raw)
                fail("Expected rejection for '$raw', got '$res'")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }
    }

    // --- Safe Track IDs ---

    @Test
    fun safeTrackId_acceptsStandardIdsAndRejectsTraversalOrUnsafeChars() {
        assertTrue(SafeTrackId.isValid("550e8400-e29b-41d4-a716-446655440000"))
        assertTrue(SafeTrackId.isValid("track_123-ABC"))

        val unsafe = listOf(
            "",
            " ",
            ".",
            "..",
            "../etc/passwd",
            "..\\secret",
            "sub/track",
            "sub\\track",
            "track.m4a",
            ".hidden",
            "id?foo=bar",
            "id#frag",
            "id\u0000null",
            "a".repeat(129)
        )
        for (id in unsafe) {
            assertFalse("Expected unsafe ID '$id' to be rejected", SafeTrackId.isValid(id))
        }
    }

    // --- Streaming temp sync rename & never overwrite ---

    @Test
    fun fileStorage_streamsToUniqueFileWithoutOverwritingExisting() {
        val dir = tempFolder.newFolder("audio")
        val existing = File(dir, "track-1.m4a").apply { writeText("ORIGINAL_AUDIO_BYTES") }

        val payload = ByteArray(32 * 1024) { (it % 251).toByte() }
        val written = SyncFileStorage.writeStreamToUniqueFile(
            targetDir = dir,
            safeId = "track-1",
            extension = "m4a",
            input = ByteArrayInputStream(payload)
        )

        assertNotEquals(existing.canonicalPath, written.canonicalPath)
        assertEquals("ORIGINAL_AUDIO_BYTES", existing.readText())
        assertTrue(written.exists())
        assertEquals(payload.toList(), written.readBytes().toList())
        assertEquals(dir.canonicalFile, written.canonicalFile.parentFile)
        val leftoverTemps = dir.listFiles()?.filter { it.name.endsWith(".tmp") }.orEmpty()
        assertTrue("No temp files should remain", leftoverTemps.isEmpty())
    }

    @Test
    fun fileStorage_cleansTempFileOnEmptyOrBrokenStream() {
        val dir = tempFolder.newFolder("audio_err")

        try {
            SyncFileStorage.writeStreamToUniqueFile(
                targetDir = dir,
                safeId = "track-empty",
                extension = "m4a",
                input = ByteArrayInputStream(ByteArray(0))
            )
            fail("Expected IOException for empty stream")
        } catch (_: IOException) {
            // expected
        }

        val brokenStream = object : InputStream() {
            var count = 0
            override fun read(): Int {
                if (count++ < 16) return 42
                throw IOException("simulated disconnect")
            }
        }
        try {
            SyncFileStorage.writeStreamToUniqueFile(
                targetDir = dir,
                safeId = "track-broken",
                extension = "m4a",
                input = brokenStream
            )
            fail("Expected IOException for broken stream")
        } catch (_: IOException) {
            // expected
        }

        assertEquals(0, dir.listFiles()?.size ?: 0)
    }

    // --- Shared ID revision merge semantics ---

    private fun sampleTrack(
        id: String = "track-1",
        title: String = "Local Title",
        artist: String = "Local Artist",
        isFavorite: Boolean = false,
        favoriteRevision: Long = 0L,
        metadataRevision: Long = 0L
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        source = TrackSource.LOCAL,
        audioPath = "/tmp/$id.m4a",
        artworkPath = null,
        durationMs = 120_000L,
        addedAt = 1000L,
        isFavorite = isFavorite,
        originalUrl = "",
        favoriteRevision = favoriteRevision,
        metadataRevision = metadataRevision,
        deletedAt = 0L
    )

    private fun sampleRemote(
        id: String = "track-1",
        title: String = "Remote Title",
        artist: String = "Remote Artist",
        isFavorite: Boolean = false,
        favoriteRevision: Long = 0L,
        metadataRevision: Long = 0L
    ) = RemoteTrackDto(
        id = id,
        title = title,
        artist = artist,
        source = "LOCAL",
        durationMs = 120_000L,
        addedAt = 1000L,
        isFavorite = isFavorite,
        originalUrl = "",
        hasArtwork = false,
        favoriteRevision = favoriteRevision,
        metadataRevision = metadataRevision,
        deletedAt = 0L
    )

    @Test
    fun resolver_initialLegacyFavoriteConflictProtectsFavoriteAndBumpsRevision() {
        val local = sampleTrack(isFavorite = false, favoriteRevision = 0L, metadataRevision = 0L)
        val remote = sampleRemote(isFavorite = true, favoriteRevision = 0L, metadataRevision = 0L)

        val plan = SyncConflictResolver.planSharedTrackMerge(local, remote)

        assertTrue(plan.localNeedsUpdate)
        assertTrue(plan.mergedLocal.isFavorite)
        assertEquals(1L, plan.mergedLocal.favoriteRevision)
        // Metadata tie preserves local title/artist
        assertEquals("Local Title", plan.mergedLocal.title)
        assertEquals("Local Artist", plan.mergedLocal.artist)
        assertEquals(0L, plan.mergedLocal.metadataRevision)

        assertTrue(plan.remoteNeedsUpdate)
        val patch = plan.remotePatch
        assertNotNull(patch)
        assertEquals(0L, patch!!.expectedFavoriteRevision)
        assertEquals(0L, patch.expectedMetadataRevision)
        assertTrue(patch.isFavorite)
        assertEquals(1L, patch.favoriteRevision)
        // Metadata tie preserves remote title/artist in PATCH
        assertEquals("Remote Title", patch.title)
        assertEquals("Remote Artist", patch.artist)
        assertEquals(0L, patch.metadataRevision)
    }

    @Test
    fun resolver_equalNonZeroFavoriteConflictOrsAndBumpsRevision() {
        val local = sampleTrack(isFavorite = true, favoriteRevision = 3L, metadataRevision = 2L)
        val remote = sampleRemote(isFavorite = false, favoriteRevision = 3L, metadataRevision = 2L)

        val plan = SyncConflictResolver.planSharedTrackMerge(local, remote)

        assertTrue(plan.localNeedsUpdate)
        assertTrue(plan.mergedLocal.isFavorite)
        assertEquals(4L, plan.mergedLocal.favoriteRevision)
        assertEquals("Local Title", plan.mergedLocal.title)

        assertTrue(plan.remoteNeedsUpdate)
        val patch = plan.remotePatch!!
        assertEquals(3L, patch.expectedFavoriteRevision)
        assertEquals(2L, patch.expectedMetadataRevision)
        assertTrue(patch.isFavorite)
        assertEquals(4L, patch.favoriteRevision)
        assertEquals("Remote Title", patch.title)
        assertEquals("Remote Artist", patch.artist)
        assertEquals(2L, patch.metadataRevision)
    }

    @Test
    fun resolver_higherFavoriteRevisionWinsEvenWhenUnfavoriting() {
        val local = sampleTrack(isFavorite = true, favoriteRevision = 1L, metadataRevision = 1L)
        val remote = sampleRemote(isFavorite = false, favoriteRevision = 2L, metadataRevision = 1L)

        val plan = SyncConflictResolver.planSharedTrackMerge(local, remote)

        assertTrue(plan.localNeedsUpdate)
        assertFalse(plan.mergedLocal.isFavorite)
        assertEquals(2L, plan.mergedLocal.favoriteRevision)
        assertEquals("Local Title", plan.mergedLocal.title)
        assertFalse(plan.remoteNeedsUpdate)
        assertNull(plan.remotePatch)
    }

    @Test
    fun resolver_localHigherMetadataAndFavoriteWinsAndPatchesRemote() {
        val local = sampleTrack(
            title = "Edited Local",
            artist = "Edited Artist",
            isFavorite = false,
            favoriteRevision = 5L,
            metadataRevision = 4L
        )
        val remote = sampleRemote(
            title = "Old Remote",
            artist = "Old Artist",
            isFavorite = true,
            favoriteRevision = 2L,
            metadataRevision = 1L
        )

        val plan = SyncConflictResolver.planSharedTrackMerge(local, remote)

        assertFalse(plan.localNeedsUpdate)
        assertTrue(plan.remoteNeedsUpdate)
        val patch = plan.remotePatch!!
        assertEquals(2L, patch.expectedFavoriteRevision)
        assertEquals(1L, patch.expectedMetadataRevision)
        assertFalse(patch.isFavorite)
        assertEquals(5L, patch.favoriteRevision)
        assertEquals("Edited Local", patch.title)
        assertEquals("Edited Artist", patch.artist)
        assertEquals(4L, patch.metadataRevision)
    }

    @Test
    fun resolver_remoteHigherMetadataWinsAndLocalPreservesFavoriteWhenLocalFavHigher() {
        val local = sampleTrack(
            title = "Old Local",
            artist = "Old Local Artist",
            isFavorite = true,
            favoriteRevision = 4L,
            metadataRevision = 1L
        )
        val remote = sampleRemote(
            title = "New Remote",
            artist = "New Remote Artist",
            isFavorite = false,
            favoriteRevision = 2L,
            metadataRevision = 3L
        )

        val plan = SyncConflictResolver.planSharedTrackMerge(local, remote)

        assertTrue(plan.localNeedsUpdate)
        assertTrue(plan.mergedLocal.isFavorite)
        assertEquals(4L, plan.mergedLocal.favoriteRevision)
        assertEquals("New Remote", plan.mergedLocal.title)
        assertEquals("New Remote Artist", plan.mergedLocal.artist)
        assertEquals(3L, plan.mergedLocal.metadataRevision)

        assertTrue(plan.remoteNeedsUpdate)
        val patch = plan.remotePatch!!
        assertEquals(2L, patch.expectedFavoriteRevision)
        assertEquals(3L, patch.expectedMetadataRevision)
        assertTrue(patch.isFavorite)
        assertEquals(4L, patch.favoriteRevision)
        assertEquals("New Remote", patch.title)
        assertEquals("New Remote Artist", patch.artist)
        assertEquals(3L, patch.metadataRevision)
    }

    @Test
    fun resolver_equalRevisionsWithSameFavoriteAndDifferentMetadataProducesNoOp() {
        val local = sampleTrack(
            title = "Local Custom",
            artist = "Local A",
            isFavorite = true,
            favoriteRevision = 2L,
            metadataRevision = 2L
        )
        val remote = sampleRemote(
            title = "Remote Custom",
            artist = "Remote B",
            isFavorite = true,
            favoriteRevision = 2L,
            metadataRevision = 2L
        )

        val plan = SyncConflictResolver.planSharedTrackMerge(local, remote)

        assertFalse(plan.localNeedsUpdate)
        assertFalse(plan.remoteNeedsUpdate)
        assertNull(plan.remotePatch)
    }
}
