package com.cartune.player.service

import com.cartune.player.data.local.prefs.LastQueueSnapshot
import com.cartune.player.data.local.prefs.PreferencesManager
import com.cartune.player.data.model.Playlist
import com.cartune.player.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAndResumptionTest {

    private val song1 = song(1L, "Midnight Drive", "Synthwave", "Night Album", "/music/drive", "Drive", 200_000L, 100L)
    private val song2 = song(2L, "Electric Pulse", "Neon Crew", "Neon Album", "/music/drive", "Drive", 180_000L, 300L)
    private val song3 = song(3L, "Morning Sun", "Acoustic Folk", "Dawn", "/music/chill", "Chill", 220_000L, 200L)
    private val song4 = song(4L, "Bass Thunder", "Subwoofer", "Heavy", "/music/gym", "Gym", 190_000L, 400L)

    private val visibleSongs = listOf(song1, song2, song3, song4)
    private val workoutPlaylist = Playlist(id = 10L, name = "Workout", songIds = listOf(4L, 2L))
    private val roadTripPlaylist = Playlist(id = 20L, name = "Road Trip", songIds = listOf(1L, 3L))
    private val playlists = listOf(workoutPlaylist, roadTripPlaylist)
    private val favoritesOrdered = listOf(3L, 1L)

    @Test
    fun songIdsCsvRoundTripsAndCapsAtMax() {
        val original = listOf(10L, 20L, 30L)
        assertEquals(original, PreferencesManager.parseSongIdsCsv(PreferencesManager.encodeSongIdsCsv(original)))
        assertEquals(emptyList<Long>(), PreferencesManager.parseSongIdsCsv(""))
        assertEquals(emptyList<Long>(), PreferencesManager.parseSongIdsCsv(null))

        val huge = (1L..700L).toList()
        val encoded = PreferencesManager.encodeSongIdsCsv(huge)
        val parsed = PreferencesManager.parseSongIdsCsv(encoded)
        assertEquals(PreferencesManager.MAX_SAVED_QUEUE_SONGS, parsed.size)
        assertEquals(1L, parsed.first())
        assertEquals(PreferencesManager.MAX_SAVED_QUEUE_SONGS.toLong(), parsed.last())
    }

    @Test
    fun inferSourceKeyParsesBrowsePrefixes() {
        assertEquals("playlist:favorites", VoiceSearchResolver.inferSourceKey("play:playlist:favorites:12"))
        assertEquals("playlist:10", VoiceSearchResolver.inferSourceKey("play:playlist:10:4"))
        assertEquals("folder:abc", VoiceSearchResolver.inferSourceKey("play:folder:abc:2"))
        assertEquals("album:xyz", VoiceSearchResolver.inferSourceKey("play:album:xyz:3"))
        assertEquals("artist:bob", VoiceSearchResolver.inferSourceKey("play:artist:bob:1"))
        assertEquals("playlist:all", VoiceSearchResolver.inferSourceKey("play:all:1"))
        assertEquals("custom", VoiceSearchResolver.inferSourceKey("song:1"))
    }

    @Test
    fun restoreQueuePrefersDynamicPlaylistAndPreservesPosition() {
        val saved = LastQueueSnapshot(
            sourceKey = "playlist:10",
            sourceLabel = "Workout",
            songIds = listOf(4L),
            currentSongId = 2L,
            positionMs = 45_000L
        )
        val restored = VoiceSearchResolver.resolveRestoredQueue(saved, visibleSongs, playlists, favoritesOrdered)
        assertNotNull(restored)
        assertEquals(listOf(4L, 2L), restored!!.songs.map { it.id })
        assertEquals(1, restored.startIndex)
        assertEquals(45_000L, restored.startPositionMs)
        assertEquals("Workout", restored.sourceLabel)
    }

    @Test
    fun restoreQueueHandlesFavoritesDeletedPlaylistAndEmptyFirstLaunch() {
        val favSaved = LastQueueSnapshot(
            sourceKey = "playlist:favorites",
            sourceLabel = "Favor list",
            currentSongId = 1L,
            positionMs = 15_000L
        )
        val favRestored = VoiceSearchResolver.resolveRestoredQueue(favSaved, visibleSongs, playlists, favoritesOrdered)
        assertEquals(listOf(3L, 1L), favRestored!!.songs.map { it.id })
        assertEquals(1, favRestored.startIndex)
        assertEquals(15_000L, favRestored.startPositionMs)

        // Deleted playlist falls back to saved songIds order and resets pos if track missing
        val deletedSaved = LastQueueSnapshot(
            sourceKey = "playlist:999",
            sourceLabel = "Old List",
            songIds = listOf(3L, 2L),
            currentSongId = 999L,
            positionMs = 60_000L
        )
        val fallback = VoiceSearchResolver.resolveRestoredQueue(deletedSaved, visibleSongs, playlists, favoritesOrdered)
        assertEquals(listOf(3L, 2L), fallback!!.songs.map { it.id })
        assertEquals(0, fallback.startIndex)
        assertEquals(0L, fallback.startPositionMs)

        // Empty first-ever snapshot defaults to All Music
        val emptyRestored = VoiceSearchResolver.resolveRestoredQueue(
            LastQueueSnapshot(),
            visibleSongs,
            playlists,
            favoritesOrdered
        )
        assertEquals(visibleSongs.map { it.id }, emptyRestored!!.songs.map { it.id })
        assertEquals("All Music", emptyRestored.sourceLabel)
        assertEquals(0, emptyRestored.startIndex)
    }

    @Test
    fun voiceSearchResolvesResumePlaylistsAndTracks() {
        val lastQueue = VoiceSearchResolver.resolveRestoredQueue(
            LastQueueSnapshot(sourceKey = "playlist:20", sourceLabel = "Road Trip", currentSongId = 3L, positionMs = 12_000L),
            visibleSongs,
            playlists,
            favoritesOrdered
        )

        listOf("", "music", "my playlist", "resume", "play vibecast").forEach { rawQuery ->
            val cleaned = if (rawQuery == "play vibecast") "vibecast" else rawQuery
            val res = VoiceSearchResolver.resolveVoiceSearch(cleaned, null, visibleSongs, playlists, favoritesOrdered, lastQueue)
            assertEquals("Road Trip", res!!.sourceLabel)
            assertEquals(1, res.startIndex)
            assertEquals(12_000L, res.startPositionMs)
        }

        val fav = VoiceSearchResolver.resolveVoiceSearch("liked songs", null, visibleSongs, playlists, favoritesOrdered, lastQueue)
        assertEquals("Favor list", fav!!.sourceLabel)
        assertEquals(listOf(3L, 1L), fav.songs.map { it.id })

        val workout = VoiceSearchResolver.resolveVoiceSearch("workout playlist", null, visibleSongs, playlists, favoritesOrdered, lastQueue)
        assertEquals("Workout", workout!!.sourceLabel)
        assertEquals(listOf(4L, 2L), workout.songs.map { it.id })

        val track = VoiceSearchResolver.resolveVoiceSearch("Electric Pulse", null, visibleSongs, playlists, favoritesOrdered, lastQueue)
        assertEquals("All Music", track!!.sourceLabel)
        assertEquals(2L, track.songs[track.startIndex].id)

        val unknown = VoiceSearchResolver.resolveVoiceSearch("zzzz_no_match_zzzz", null, visibleSongs, playlists, favoritesOrdered, lastQueue)
        assertEquals("Road Trip", unknown!!.sourceLabel)
    }

    @Test
    fun recentRootAndResumeItemHaveExpectedFlags() {
        val recentRoot = MediaBrowseTree.recentRootItem()
        assertEquals(MediaBrowseTree.RECENT_ROOT_ID, recentRoot.mediaId)
        assertTrue(recentRoot.mediaMetadata.isBrowsable == true)
        assertFalse(recentRoot.mediaMetadata.isPlayable == true)
        assertTrue(MediaBrowseTree.isKnownBrowsableNode(MediaBrowseTree.RECENT_ROOT_ID))

        val resumeItem = MediaBrowseTree.resumeLastPlaylistItem(
            sourceLabel = "Workout",
            currentSong = song4,
            trackCount = 2
        )
        assertEquals(MediaBrowseTree.RESUME_LAST_PLAYLIST_ID, resumeItem.mediaId)
        assertEquals("Resume: Workout", resumeItem.mediaMetadata.title.toString())
        assertTrue(resumeItem.mediaMetadata.isPlayable == true)
        assertFalse(resumeItem.mediaMetadata.isBrowsable == true)
    }

    private fun song(
        id: Long,
        title: String,
        artist: String,
        album: String,
        folderPath: String,
        folderName: String,
        durationMs: Long,
        dateAdded: Long
    ): Song {
        // Android's Uri.EMPTY stub is null in plain JVM unit tests, so construct Song via Unsafe
        // and populate all fields directly (VoiceSearchResolver never dereferences contentUri).
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val instance = unsafeClass.getMethod("allocateInstance", Class::class.java)
            .invoke(theUnsafe, Song::class.java) as Song
        fun set(name: String, value: Any?) {
            val field = Song::class.java.getDeclaredField(name)
            field.isAccessible = true
            field.set(instance, value)
        }
        set("id", id)
        set("contentUri", null)
        set("title", title)
        set("artist", artist)
        set("album", album)
        set("albumId", id)
        set("albumArtUri", null)
        set("durationMs", durationMs)
        set("folderPath", folderPath)
        set("folderName", folderName)
        set("displayName", "$title.mp3")
        set("dateAdded", dateAdded)
        set("sizeBytes", 1000L)
        set("mimeType", "audio/mpeg")
        return instance
    }
}
