package com.cartune.player.data

import androidx.media3.common.Player
import com.cartune.player.data.model.EqualizerState
import com.cartune.player.data.model.FolderScopedItem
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
}
