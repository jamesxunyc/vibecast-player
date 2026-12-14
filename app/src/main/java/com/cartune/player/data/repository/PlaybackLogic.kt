package com.cartune.player.data.repository

import androidx.media3.common.Player
import com.cartune.player.audio.EqualizerBands
import com.cartune.player.data.model.EqualizerPreset
import com.cartune.player.data.model.EqualizerState
import com.cartune.player.data.model.FolderScopedItem
import com.cartune.player.data.model.MusicFolder

object PlaybackLogic {

    fun nextRepeatMode(current: Int): Int {
        return when (current) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun <T : FolderScopedItem> filterVisibleSongs(songs: List<T>, excludedPaths: Set<String>): List<T> {
        if (excludedPaths.isEmpty()) return songs
        return songs.filterNot { it.folderPath in excludedPaths }
    }

    fun buildFolders(songs: List<FolderScopedItem>, excludedPaths: Set<String>): List<MusicFolder> {
        return songs
            .groupBy { it.folderPath }
            .map { (path, folderSongs) ->
                val name = folderSongs.firstOrNull()?.folderName?.ifBlank { path } ?: path
                MusicFolder(
                    path = path,
                    name = name,
                    songCount = folderSongs.size,
                    isExcluded = path in excludedPaths
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    /**
     * Cycles: Off -> presets[0] -> presets[1] -> ... -> presets[last] -> Off.
     * If currently enabled on an unsaved custom curve, switches to the first preset (or Off if empty).
     */
    fun nextEqualizerSelection(state: EqualizerState): Pair<Boolean, EqualizerPreset?> {
        val presets = state.presets
        if (presets.isEmpty()) {
            return !state.enabled to null
        }
        if (!state.enabled) {
            return true to presets.first()
        }
        val currentIdx = presets.indexOfFirst { it.id == state.activePresetId }
        return when {
            currentIdx < 0 -> true to presets.first()
            currentIdx + 1 < presets.size -> true to presets[currentIdx + 1]
            else -> false to null
        }
    }

    fun sanitizeFileName(rawName: String, originalDisplayName: String): Pair<String, String>? {
        val cleaned = rawName
            .replace(Regex("[/\\\\:*?\"<>|]"), "")
            .trim()
        if (cleaned.isEmpty()) return null

        val originalExt = originalDisplayName.substringAfterLast('.', "")
        val baseTitle = if (originalExt.isNotEmpty() &&
            cleaned.endsWith(".$originalExt", ignoreCase = true)
        ) {
            cleaned.dropLast(originalExt.length + 1).trim()
        } else {
            cleaned
        }
        if (baseTitle.isEmpty()) return null

        val fullDisplayName = if (originalExt.isNotEmpty()) {
            "$baseTitle.$originalExt"
        } else {
            baseTitle
        }
        return baseTitle to fullDisplayName
    }
}

object BuiltInEqPresets {
    val ALL: List<EqualizerPreset> = listOf(
        EqualizerPreset(
            id = "flat",
            name = "Flat",
            isBuiltIn = true,
            preampDb = 0f,
            bandGainsDb = EqualizerBands.FLAT_GAINS
        ),
        EqualizerPreset(
            id = "bass_boost",
            name = "Bass Boost",
            isBuiltIn = true,
            preampDb = -2f,
            bandGainsDb = listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f)
        ),
        EqualizerPreset(
            id = "rock",
            name = "Rock",
            isBuiltIn = true,
            preampDb = -1f,
            bandGainsDb = listOf(4f, 3f, 2f, -1f, -2f, 0f, 2f, 4f, 4f, 3f)
        ),
        EqualizerPreset(
            id = "pop",
            name = "Pop",
            isBuiltIn = true,
            preampDb = -1f,
            bandGainsDb = listOf(-1f, 1f, 3f, 4f, 3f, 0f, -1f, -1f, 1f, 2f)
        ),
        EqualizerPreset(
            id = "jazz",
            name = "Jazz",
            isBuiltIn = true,
            preampDb = 0f,
            bandGainsDb = listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 3f, 4f)
        ),
        EqualizerPreset(
            id = "classical",
            name = "Classical",
            isBuiltIn = true,
            preampDb = 0f,
            bandGainsDb = listOf(4f, 3f, 2f, 1f, -1f, -1f, 0f, 2f, 3f, 4f)
        ),
        EqualizerPreset(
            id = "vocal",
            name = "Vocal",
            isBuiltIn = true,
            preampDb = 0f,
            bandGainsDb = listOf(-3f, -2f, -1f, 1f, 4f, 5f, 4f, 2f, 0f, -1f)
        )
    )
}
