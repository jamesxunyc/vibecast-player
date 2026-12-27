package com.cartune.player.data

import androidx.media3.common.Player
import com.cartune.player.data.model.EqualizerState
import com.cartune.player.data.model.FolderScopedItem
import com.cartune.player.data.model.Song
import com.cartune.player.data.repository.BuiltInEqPresets
import com.cartune.player.data.repository.PlaybackLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackAndPresetLogicTest {

    private data class TestSong(
        val id: Long,
        override val folderPath: String,
        override val folderName: String
    ) : FolderScopedItem

    @Test
    fun repeatModeCyclesOffAllOneOff() {
        assertEquals(Player.REPEAT_MODE_ALL, PlaybackLogic.nextRepeatMode(Player.REPEAT_MODE_OFF))
        assertEquals(Player.REPEAT_MODE_ONE, PlaybackLogic.nextRepeatMode(Player.REPEAT_MODE_ALL))
        assertEquals(Player.REPEAT_MODE_OFF, PlaybackLogic.nextRepeatMode(Player.REPEAT_MODE_ONE))
    }

    @Test
    fun equalizerPresetCyclingTraversesAllPresetsAndTurnsOff() {
        val presets = BuiltInEqPresets.ALL
        var state = EqualizerState(
            enabled = false,
            activePresetId = presets.first().id,
            presets = presets
        )

        val visited = mutableListOf<String>()
        for (i in presets.indices) {
            val (enabled, nextPreset) = PlaybackLogic.nextEqualizerSelection(state)
            assertTrue(enabled)
            visited.add(nextPreset!!.id)
            state = state.copy(enabled = enabled, activePresetId = nextPreset.id)
        }
        assertEquals(presets.map { it.id }, visited)

        val (offEnabled, offPreset) = PlaybackLogic.nextEqualizerSelection(state)
        assertFalse(offEnabled)
        assertNull(offPreset)
    }

    @Test
    fun folderExclusionFiltersSongsAndMarksFolders() {
        val tracks = listOf(
            TestSong(1, "/music/rock", "rock"),
            TestSong(2, "/music/rock", "rock"),
            TestSong(3, "/recordings", "recordings")
        )
        val excluded = setOf("/recordings")

        val visible = PlaybackLogic.filterVisibleSongs(tracks, excluded)
        assertEquals(listOf(1L, 2L), visible.map { it.id })

        val folders = PlaybackLogic.buildFolders(tracks, excluded)
        assertEquals(2, folders.size)
        val recordings = folders.first { it.path == "/recordings" }
        val rock = folders.first { it.path == "/music/rock" }
        assertTrue(recordings.isExcluded)
        assertFalse(rock.isExcluded)
        assertEquals(2, rock.songCount)
    }

    @Test
    fun sanitizeFileNamePreservesExtensionAndRejectsInvalidNames() {
        assertEquals(
            "New Track" to "New Track.flac",
            PlaybackLogic.sanitizeFileName("New Track", "old_track.flac")
        )
        assertEquals(
            "CleanName" to "CleanName.mp3",
            PlaybackLogic.sanitizeFileName("Clean/Name?.mp3", "song.mp3")
        )
        assertNull(PlaybackLogic.sanitizeFileName("   ///  ", "song.mp3"))
    }

    @Test
    fun minDurationFilterSkipsShortSoundEffectsAndCountsHidden() {
        val sfx = makeSong(1L, 3_500L)
        val ring = makeSong(2L, 14_999L)
        val boundary = makeSong(3L, 15_000L)
        val song = makeSong(4L, 210_000L)
        val all = listOf(sfx, ring, boundary, song)

        assertEquals(all, PlaybackLogic.filterByMinDuration(all, 0))
        assertEquals(0, PlaybackLogic.countShortAudio(all, 0))

        assertEquals(listOf(boundary, song), PlaybackLogic.filterByMinDuration(all, 15))
        assertEquals(2, PlaybackLogic.countShortAudio(all, 15))

        assertEquals(listOf(song), PlaybackLogic.filterByMinDuration(all, 30))
        assertEquals(3, PlaybackLogic.countShortAudio(all, 30))
    }

    @Test
    fun autoVolumeAppliesOnlyOnAndroidAutoAndCyclesPresets() {
        assertEquals(1.0f, PlaybackLogic.effectiveAutoVolume(50, isAndroidAutoConnected = false), 0.0001f)
        assertEquals(1.0f, PlaybackLogic.effectiveAutoVolume(100, isAndroidAutoConnected = true), 0.0001f)
        assertEquals(0.7f, PlaybackLogic.effectiveAutoVolume(70, isAndroidAutoConnected = true), 0.0001f)
        assertEquals(0.1f, PlaybackLogic.effectiveAutoVolume(0, isAndroidAutoConnected = true), 0.0001f)
        assertEquals(1.0f, PlaybackLogic.effectiveAutoVolume(150, isAndroidAutoConnected = true), 0.0001f)

        assertEquals(85, PlaybackLogic.nextAutoVolumePercent(100))
        assertEquals(70, PlaybackLogic.nextAutoVolumePercent(85))
        assertEquals(50, PlaybackLogic.nextAutoVolumePercent(70))
        assertEquals(30, PlaybackLogic.nextAutoVolumePercent(50))
        assertEquals(100, PlaybackLogic.nextAutoVolumePercent(30))
        assertEquals(70, PlaybackLogic.nextAutoVolumePercent(76))
        assertEquals(30, PlaybackLogic.nextAutoVolumePercent(40))
        assertEquals(100, PlaybackLogic.nextAutoVolumePercent(25))

        assertTrue(PlaybackLogic.isAndroidAutoControllerPackage("com.google.android.projection.gearhead"))
        assertFalse(PlaybackLogic.isAndroidAutoControllerPackage("com.cartune.player"))
        assertFalse(PlaybackLogic.isAndroidAutoControllerPackage(null))
    }

    private fun makeSong(id: Long, durationMs: Long): Song {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val instance = unsafeClass.getMethod("allocateInstance", Class::class.java)
            .invoke(theUnsafe, Song::class.java) as Song
        fun set(name: String, value: Any?) {
            val f = Song::class.java.getDeclaredField(name)
            f.isAccessible = true
            f.set(instance, value)
        }
        set("id", id)
        set("contentUri", null)
        set("title", "Track $id")
        set("artist", "Artist")
        set("album", "Album")
        set("albumId", id)
        set("albumArtUri", null)
        set("durationMs", durationMs)
        set("folderPath", "/music")
        set("folderName", "Music")
        set("displayName", "track_$id.mp3")
        set("dateAdded", id)
        set("sizeBytes", 1000L)
        set("mimeType", "audio/mpeg")
        return instance
    }
}
