package com.pulse.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistTest {

    private fun track(
        id: String,
        title: String = "Title $id",
        artist: String = "Artist $id",
        addedAt: Long = 100L,
        deletedAt: Long = 0L
    ): Track = Track(
        id = id,
        title = title,
        artist = artist,
        source = TrackSource.LOCAL,
        audioPath = "/tmp/$id.mp3",
        addedAt = addedAt,
        deletedAt = deletedAt
    )

    @Test
    fun encodeDecodeRoundTripPreservesFieldsAndMissingIds() {
        val original = listOf(
            Playlist(
                id = "p1",
                name = "Workout",
                trackIds = listOf("t1", "missing_id", "t2"),
                coverUri = "content://media/external/images/1"
            ),
            Playlist(
                id = "p2",
                name = "Chill",
                trackIds = emptyList(),
                coverUri = null
            )
        )
        val encoded = PlaylistLogic.encode(original)
        val decoded = PlaylistLogic.decode(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun decodeGuardsMalformedBlankAndDuplicateEntries() {
        assertTrue(PlaylistLogic.decode(null).isEmpty())
        assertTrue(PlaylistLogic.decode("").isEmpty())
        assertTrue(PlaylistLogic.decode("{not-json").isEmpty())

        val messy = """
            [
              {"id":"p1","name":"  Focus ","trackIds":["a","b","a"," "],"coverUri":"  "},
              {"id":"p1","name":"Duplicate ID","trackIds":["c"]},
              {"id":" ","name":"No ID"},
              {"id":"p2","name":"   "}
            ]
        """.trimIndent()
        val decoded = PlaylistLogic.decode(messy)
        assertEquals(1, decoded.size)
        assertEquals("p1", decoded[0].id)
        assertEquals("Focus", decoded[0].name)
        assertEquals(listOf("a", "b"), decoded[0].trackIds)
        assertNull(decoded[0].coverUri)
    }

    @Test
    fun createRenameDeleteAndCoverMutations() {
        var list = PlaylistLogic.create(emptyList(), "  My Mix ", "p1")
        assertEquals(1, list.size)
        assertEquals("My Mix", list[0].name)

        // Blank name and duplicate ID are ignored
        assertEquals(list, PlaylistLogic.create(list, "   ", "p2"))
        assertEquals(list, PlaylistLogic.create(list, "Other", "p1"))

        list = PlaylistLogic.rename(list, "p1", "  Roadtrip ")
        assertEquals("Roadtrip", list[0].name)
        assertEquals("Roadtrip", PlaylistLogic.rename(list, "p1", "   ")[0].name)

        list = PlaylistLogic.setCover(list, "p1", "content://img/42")
        assertEquals("content://img/42", list[0].coverUri)
        list = PlaylistLogic.setCover(list, "p1", "   ")
        assertNull(list[0].coverUri)

        list = PlaylistLogic.delete(list, "p1")
        assertTrue(list.isEmpty())
    }

    @Test
    fun movePlaylistUpDownAndClampBounds() {
        val initial = listOf(
            Playlist("1", "One"),
            Playlist("2", "Two"),
            Playlist("3", "Three")
        )
        assertEquals(initial.map { it.id }, PlaylistLogic.movePlaylist(initial, "1", -1).map { it.id })
        assertEquals(listOf("2", "1", "3"), PlaylistLogic.movePlaylist(initial, "1", 1).map { it.id })
        assertEquals(listOf("1", "3", "2"), PlaylistLogic.movePlaylist(initial, "3", -1).map { it.id })
        assertEquals(initial.map { it.id }, PlaylistLogic.movePlaylist(initial, "3", 1).map { it.id })
    }

    @Test
    fun addRemoveSetAndMoveTracks() {
        var list = listOf(Playlist("p1", "Mix", listOf("t1", "t2")))
        list = PlaylistLogic.addTracks(list, "p1", listOf("t2", "t3"))
        assertEquals(listOf("t1", "t2", "t3"), list[0].trackIds)

        list = PlaylistLogic.moveTrack(list, "p1", "t3", -1)
        assertEquals(listOf("t1", "t3", "t2"), list[0].trackIds)

        list = PlaylistLogic.removeTrack(list, "p1", "t3")
        assertEquals(listOf("t1", "t2"), list[0].trackIds)

        list = PlaylistLogic.setTracks(list, "p1", listOf("x", "y", "x"))
        assertEquals(listOf("x", "y"), list[0].trackIds)
    }

    @Test
    fun recentlyAddedFiltersDeletedSortsDescAndLimitsTo50() {
        val tracks = (1..60).map { i ->
            track(id = "t$i", addedAt = i.toLong(), deletedAt = 0L)
        } + track(id = "deleted", addedAt = 999L, deletedAt = 1234L)

        val recent = PlaylistLogic.recentlyAdded(tracks)
        assertEquals(50, recent.size)
        assertEquals("t60", recent.first().id)
        assertEquals("t11", recent.last().id)
        assertTrue(recent.none { it.id == "deleted" })
    }

    @Test
    fun resolveTracksExcludesMissingAndDeletedWithoutMutatingIds() {
        val playlist = Playlist("p1", "Mix", listOf("t1", "deleted", "missing", "t2"))
        val tracks = listOf(
            track("t1"),
            track("deleted", deletedAt = 50L),
            track("t2")
        )
        val resolved = PlaylistLogic.resolveTracks(playlist, tracks)
        assertEquals(listOf("t1", "t2"), resolved.map { it.id })
        assertEquals(2, PlaylistLogic.missingTrackCount(playlist, tracks))
        assertEquals(listOf("t1", "deleted", "missing", "t2"), playlist.trackIds)
    }

    @Test
    fun filterSelectableTracksExcludesDeletedAndMatchesTitleOrArtist() {
        val tracks = listOf(
            track("1", title = "Midnight City", artist = "M83", addedAt = 10L),
            track("2", title = "Solar Power", artist = "Lorde", addedAt = 20L),
            track("3", title = "Midnight Train", artist = "Deleted", addedAt = 30L, deletedAt = 1L)
        )
        val byTitle = PlaylistLogic.filterSelectableTracks(tracks, "mid")
        assertEquals(listOf("1"), byTitle.map { it.id })

        val byArtist = PlaylistLogic.filterSelectableTracks(tracks, "lorde")
        assertEquals(listOf("2"), byArtist.map { it.id })

        val allActive = PlaylistLogic.filterSelectableTracks(tracks, "")
        assertEquals(listOf("2", "1"), allActive.map { it.id })
    }
}
