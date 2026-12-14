package com.cartune.player.service

import androidx.media3.common.Player
import com.cartune.player.R
import com.cartune.player.data.model.EqualizerState
import com.cartune.player.data.repository.BuiltInEqPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoUiMappingTest {

    @Test
    fun repeatModesMapToDistinctDrawableResources() {
        val off = AutoIconResolver.repeatIconRes(Player.REPEAT_MODE_OFF)
        val all = AutoIconResolver.repeatIconRes(Player.REPEAT_MODE_ALL)
        val one = AutoIconResolver.repeatIconRes(Player.REPEAT_MODE_ONE)

        assertEquals(R.drawable.ic_repeat_off, off)
        assertEquals(R.drawable.ic_repeat_all, all)
        assertEquals(R.drawable.ic_repeat_one, one)
        assertEquals(3, setOf(off, all, one).size)
    }

    @Test
    fun equalizerPresetsMapToDistinctBadgesAndFormattedArtistLabels() {
        val offRes = AutoIconResolver.eqIconRes(enabled = false, activePresetId = "rock")
        assertEquals(R.drawable.ic_eq_off, offRes)

        val expectedBuiltInIcons = mapOf(
            "flat" to R.drawable.ic_eq_flat,
            "bass_boost" to R.drawable.ic_eq_bass,
            "rock" to R.drawable.ic_eq_rock,
            "pop" to R.drawable.ic_eq_pop,
            "jazz" to R.drawable.ic_eq_jazz,
            "classical" to R.drawable.ic_eq_classical,
            "vocal" to R.drawable.ic_eq_vocal
        )
        expectedBuiltInIcons.forEach { (presetId, expectedRes) ->
            assertEquals(expectedRes, AutoIconResolver.eqIconRes(enabled = true, activePresetId = presetId))
        }
        assertEquals(
            R.drawable.ic_eq_custom,
            AutoIconResolver.eqIconRes(enabled = true, activePresetId = "custom_123")
        )

        val offState = EqualizerState(enabled = false, activePresetId = "jazz", presets = BuiltInEqPresets.ALL)
        assertEquals("EQ: Off", AutoIconResolver.eqBadgeLabel(offState))
        assertEquals("Miles Davis • EQ: Off", AutoIconResolver.formatArtistWithEq("Miles Davis", offState))

        val jazzState = EqualizerState(enabled = true, activePresetId = "jazz", presets = BuiltInEqPresets.ALL)
        assertEquals("EQ: Jazz", AutoIconResolver.eqBadgeLabel(jazzState))
        assertEquals("Miles Davis • EQ: Jazz", AutoIconResolver.formatArtistWithEq("Miles Davis", jazzState))
        assertEquals("Unknown Artist • EQ: Jazz", AutoIconResolver.formatArtistWithEq("", jazzState))
    }

    @Test
    fun playlistBrowseIdsResolveSmartAndUserKeys() {
        assertEquals("favorites", MediaBrowseTree.resolvePlaylistKey("playlist:favorites"))
        assertEquals("recent", MediaBrowseTree.resolvePlaylistKey("playlist:recent"))
        assertEquals("all", MediaBrowseTree.resolvePlaylistKey("playlist:all"))
        assertEquals("42", MediaBrowseTree.resolvePlaylistKey("playlist:42"))
        assertEquals("favorites", MediaBrowseTree.resolvePlaylistKey("play:playlist_all:favorites"))
        assertEquals("favorites", MediaBrowseTree.resolvePlaylistKey("play:playlist:favorites:123"))
        assertEquals("recent", MediaBrowseTree.resolvePlaylistKey("play:playlist_all:recent"))
        assertEquals("42", MediaBrowseTree.resolvePlaylistKey("play:playlist:42:999"))
    }

    @Test
    fun shuffleButtonVisibilityAndIconsFollowRepeatAllAndState() {
        assertFalse(AutoIconResolver.shouldShowShuffleButton(Player.REPEAT_MODE_OFF))
        assertFalse(AutoIconResolver.shouldShowShuffleButton(Player.REPEAT_MODE_ONE))
        assertTrue(AutoIconResolver.shouldShowShuffleButton(Player.REPEAT_MODE_ALL))

        val shuffleOn = AutoIconResolver.shuffleIconRes(true)
        val shuffleOff = AutoIconResolver.shuffleIconRes(false)
        assertEquals(R.drawable.ic_shuffle_on, shuffleOn)
        assertEquals(R.drawable.ic_shuffle_off, shuffleOff)
        assertNotEquals(shuffleOn, shuffleOff)

        val likeOn = AutoIconResolver.likeIconRes(true)
        val likeOff = AutoIconResolver.likeIconRes(false)
        assertEquals(R.drawable.ic_like_on, likeOn)
        assertEquals(R.drawable.ic_like_off, likeOff)
        assertNotEquals(likeOn, likeOff)

        assertEquals(
            listOf(
                PlaybackService.ACTION_TOGGLE_SHUFFLE,
                PlaybackService.ACTION_CYCLE_REPEAT,
                PlaybackService.ACTION_CYCLE_EQ,
                PlaybackService.ACTION_TOGGLE_LIKE
            ),
            AutoIconResolver.orderedActionIds(Player.REPEAT_MODE_ALL)
        )
        assertEquals(
            listOf(
                PlaybackService.ACTION_CYCLE_REPEAT,
                PlaybackService.ACTION_CYCLE_EQ,
                PlaybackService.ACTION_TOGGLE_LIKE
            ),
            AutoIconResolver.orderedActionIds(Player.REPEAT_MODE_OFF)
        )
        assertEquals(
            listOf(
                PlaybackService.ACTION_CYCLE_REPEAT,
                PlaybackService.ACTION_CYCLE_EQ,
                PlaybackService.ACTION_TOGGLE_LIKE
            ),
            AutoIconResolver.orderedActionIds(Player.REPEAT_MODE_ONE)
        )
    }

    @Test
    fun rootTabsRespectAutoLimitAndLibraryExposesAllPhoneGroupings() {
        val rootTabs = MediaBrowseTree.rootTabs()
        assertTrue("Android Auto supports at most 4 root tabs", rootTabs.size <= 4)
        assertEquals(
            listOf(
                MediaBrowseTree.TAB_LIBRARY,
                MediaBrowseTree.TAB_FOLDERS,
                MediaBrowseTree.TAB_PLAYLISTS,
                MediaBrowseTree.TAB_EQUALIZER
            ),
            rootTabs.map { it.mediaId }
        )

        val categories = MediaBrowseTree.libraryCategories(
            folderCount = 3,
            albumCount = 5,
            artistCount = 4,
            playlistCount = 4,
            songCount = 20
        )
        assertEquals(
            listOf("Folders", "Albums", "Artists", "Playlists", "All"),
            categories.map { it.mediaMetadata.title.toString() }
        )
        assertTrue(MediaBrowseTree.isKnownBrowsableNode(MediaBrowseTree.ROOT_ID))
        assertTrue(MediaBrowseTree.isKnownBrowsableNode(MediaBrowseTree.TAB_LIBRARY))
        assertTrue(MediaBrowseTree.isKnownBrowsableNode(MediaBrowseTree.CAT_ALBUMS))
        assertTrue(MediaBrowseTree.isKnownBrowsableNode(MediaBrowseTree.CAT_ARTISTS))
        assertTrue(MediaBrowseTree.isKnownBrowsableNode(MediaBrowseTree.CAT_ALL_SONGS))
    }

    @Test
    fun paginateHandlesIntMaxValueWithoutOverflow() {
        val items = (1..10).toList()
        assertEquals(items, MediaBrowseTree.paginateItems(items, 0, Int.MAX_VALUE))
        assertEquals(emptyList<Int>(), MediaBrowseTree.paginateItems(items, 1, Int.MAX_VALUE))
        assertEquals(listOf(4, 5, 6), MediaBrowseTree.paginateItems(items, 1, 3))
    }
}
