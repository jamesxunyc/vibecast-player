package com.cartune.player.service

import android.net.Uri
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.cartune.player.R
import com.cartune.player.data.model.DiscoState
import com.cartune.player.data.model.EqualizerState
import com.cartune.player.data.model.MusicFolder
import com.cartune.player.data.model.Playlist
import com.cartune.player.data.model.Song

data class MediaGroup(
    val name: String,
    val songs: List<Song>
)

object MediaBrowseTree {
    const val ROOT_ID = "root"
    const val RECENT_ROOT_ID = "root_recent"

    // 4 root tabs (Android Auto maximum)
    const val TAB_LIBRARY = "tab_library"
    const val TAB_FOLDERS = "tab_folders"
    const val TAB_PLAYLISTS = "tab_playlists"
    const val TAB_EQUALIZER = "tab_equalizer"

    // 5 Phone UI groupings inside Library tab
    const val CAT_FOLDERS = "cat_folders"
    const val CAT_ALBUMS = "cat_albums"
    const val CAT_ARTISTS = "cat_artists"
    const val CAT_PLAYLISTS = "cat_playlists"
    const val CAT_ALL_SONGS = "cat_all_songs"

    const val PREFIX_FOLDER = "folder:"
    const val PREFIX_ALBUM = "album:"
    const val PREFIX_ARTIST = "artist:"
    const val PREFIX_PLAYLIST = "playlist:"

    const val SMART_PLAYLIST_FAVORITES = "favorites"
    const val SMART_PLAYLIST_RECENT = "recent"
    const val SMART_PLAYLIST_ALL = "all"

    const val PREFIX_EQ = "eq:"
    const val EQ_TOGGLE_ID = "eq:toggle"
    const val PREFIX_EQ_PRESET = "eq:preset:"

    const val PREFIX_DISCO = "disco:"
    const val DISCO_TOGGLE_ID = "disco:toggle"
    const val DISCO_STYLE_CYCLE_ID = "disco:style"
    const val DISCO_INTENSITY_TOGGLE_ID = "disco:intensity"

    const val PLAY_ALL_SONGS_ID = "play:all_songs"
    const val RESUME_LAST_PLAYLIST_ID = "play:resume_last"
    const val PLAY_ALL_PREFIX = "play:all:"
    const val PLAY_FOLDER_PREFIX = "play:folder:"
    const val PLAY_FOLDER_ALL_PREFIX = "play:folder_all:"
    const val PLAY_ALBUM_PREFIX = "play:album:"
    const val PLAY_ALBUM_ALL_PREFIX = "play:album_all:"
    const val PLAY_ARTIST_PREFIX = "play:artist:"
    const val PLAY_ARTIST_ALL_PREFIX = "play:artist_all:"
    const val PLAY_PLAYLIST_PREFIX = "play:playlist:"
    const val PLAY_PLAYLIST_ALL_PREFIX = "play:playlist_all:"
    const val SONG_PREFIX = "song:"

    const val EXTRA_SONG_ID = "cartune.extra.SONG_ID"

    fun rootItem(): MediaItem {
        return MediaItem.Builder()
            .setMediaId(ROOT_ID)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("VibeCast Player")
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build()
            )
            .build()
    }

    fun recentRootItem(): MediaItem {
        return MediaItem.Builder()
            .setMediaId(RECENT_ROOT_ID)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("Last Playlist")
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build()
            )
            .build()
    }

    fun resumeLastPlaylistItem(
        sourceLabel: String,
        currentSong: Song?,
        trackCount: Int,
        artworkProvider: AutoArtworkProvider? = null
    ): MediaItem {
        val label = sourceLabel.ifBlank { "Last Playlist" }
        val subtitle = if (currentSong != null) {
            "${currentSong.title} • ${currentSong.artist}"
        } else {
            "$trackCount tracks"
        }
        val meta = MediaMetadata.Builder()
            .setTitle("Resume: $label")
            .setSubtitle(subtitle)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        if (currentSong?.albumArtUri != null) {
            meta.setArtworkUri(currentSong.albumArtUri)
        } else {
            artworkProvider?.pngBytes(R.drawable.ic_play_all)?.let {
                meta.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            }
        }
        return MediaItem.Builder()
            .setMediaId(RESUME_LAST_PLAYLIST_ID)
            .setMediaMetadata(meta.build())
            .build()
    }

    fun rootTabs(artworkProvider: AutoArtworkProvider? = null): List<MediaItem> = listOf(
        browsableFolderItem(
            mediaId = TAB_LIBRARY,
            title = "Library",
            subtitle = "Folders, Albums, Artists, Playlists, All",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            iconRes = R.drawable.ic_tab_library,
            artworkProvider = artworkProvider
        ),
        browsableFolderItem(
            mediaId = TAB_FOLDERS,
            title = "Folders",
            subtitle = null,
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            iconRes = R.drawable.ic_tab_folders,
            artworkProvider = artworkProvider
        ),
        browsableFolderItem(
            mediaId = TAB_PLAYLISTS,
            title = "Playlists",
            subtitle = null,
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
            iconRes = R.drawable.ic_tab_playlists,
            artworkProvider = artworkProvider
        ),
        browsableFolderItem(
            mediaId = TAB_EQUALIZER,
            title = "EQ & Disco",
            subtitle = null,
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            iconRes = R.drawable.ic_tab_equalizer,
            artworkProvider = artworkProvider
        )
    )

    fun libraryCategories(
        folderCount: Int,
        albumCount: Int,
        artistCount: Int,
        playlistCount: Int,
        songCount: Int,
        artworkProvider: AutoArtworkProvider? = null
    ): List<MediaItem> = listOf(
        browsableFolderItem(
            mediaId = CAT_FOLDERS,
            title = "Folders",
            subtitle = "$folderCount folders",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            iconRes = R.drawable.ic_tab_folders,
            artworkProvider = artworkProvider
        ),
        browsableFolderItem(
            mediaId = CAT_ALBUMS,
            title = "Albums",
            subtitle = "$albumCount albums",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS,
            iconRes = R.drawable.ic_cat_albums,
            artworkProvider = artworkProvider
        ),
        browsableFolderItem(
            mediaId = CAT_ARTISTS,
            title = "Artists",
            subtitle = "$artistCount artists",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS,
            iconRes = R.drawable.ic_cat_artists,
            artworkProvider = artworkProvider
        ),
        browsableFolderItem(
            mediaId = CAT_PLAYLISTS,
            title = "Playlists",
            subtitle = "$playlistCount playlists",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
            iconRes = R.drawable.ic_tab_playlists,
            artworkProvider = artworkProvider
        ),
        browsableFolderItem(
            mediaId = CAT_ALL_SONGS,
            title = "All",
            subtitle = "$songCount tracks",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS,
            iconRes = R.drawable.ic_tab_songs,
            artworkProvider = artworkProvider
        )
    )

    fun folderItems(
        folders: List<MusicFolder>,
        artworkProvider: AutoArtworkProvider? = null
    ): List<MediaItem> {
        return folders.map { folder ->
            val mediaId = PREFIX_FOLDER + Uri.encode(folder.path)
            browsableFolderItem(
                mediaId = mediaId,
                title = folder.name,
                subtitle = "${folder.songCount} tracks",
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                iconRes = R.drawable.ic_tab_folders,
                artworkProvider = artworkProvider
            )
        }
    }

    fun groupByAlbum(songs: List<Song>): List<MediaGroup> {
        return songs.groupBy { it.album }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { MediaGroup(it.key, it.value) }
    }

    fun groupByArtist(songs: List<Song>): List<MediaGroup> {
        return songs.groupBy { it.artist }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { MediaGroup(it.key, it.value) }
    }

    fun albumItems(
        songs: List<Song>,
        artworkProvider: AutoArtworkProvider? = null
    ): List<MediaItem> {
        return groupByAlbum(songs).map { group ->
            val mediaId = PREFIX_ALBUM + Uri.encode(group.name)
            val artistHint = group.songs.firstOrNull()?.artist ?: "Unknown Artist"
            val coverUri = group.songs.firstOrNull { it.albumArtUri != null }?.albumArtUri
            val metaBuilder = MediaMetadata.Builder()
                .setTitle(group.name)
                .setSubtitle("$artistHint • ${group.songs.size} tracks")
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
            if (coverUri != null) {
                metaBuilder.setArtworkUri(coverUri)
            } else {
                artworkProvider?.pngBytes(R.drawable.ic_cat_albums)?.let {
                    metaBuilder.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                }
            }
            MediaItem.Builder()
                .setMediaId(mediaId)
                .setMediaMetadata(metaBuilder.build())
                .build()
        }
    }

    fun artistItems(
        songs: List<Song>,
        artworkProvider: AutoArtworkProvider? = null
    ): List<MediaItem> {
        return groupByArtist(songs).map { group ->
            val mediaId = PREFIX_ARTIST + Uri.encode(group.name)
            browsableFolderItem(
                mediaId = mediaId,
                title = group.name,
                subtitle = "${group.songs.size} tracks",
                mediaType = MediaMetadata.MEDIA_TYPE_ARTIST,
                iconRes = R.drawable.ic_cat_artists,
                artworkProvider = artworkProvider
            )
        }
    }

    fun playlistItems(
        playlists: List<Playlist>,
        visibleSongs: List<Song>,
        favoriteSongIds: Set<Long> = emptySet(),
        artworkProvider: AutoArtworkProvider? = null,
        resumeItem: MediaItem? = null
    ): List<MediaItem> {
        val visibleIds = visibleSongs.map { it.id }.toSet()
        val favCount = favoriteSongIds.count { it in visibleIds }
        val items = mutableListOf<MediaItem>()

        if (resumeItem != null) {
            items.add(resumeItem)
        }

        items.add(
            browsableFolderItem(
                mediaId = PREFIX_PLAYLIST + SMART_PLAYLIST_FAVORITES,
                title = "Favor list",
                subtitle = "$favCount tracks",
                mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                iconRes = R.drawable.ic_like_on,
                artworkProvider = artworkProvider
            )
        )

        playlists.forEach { playlist ->
            val availableCount = playlist.songIds.count { it in visibleIds }
            items.add(
                browsableFolderItem(
                    mediaId = PREFIX_PLAYLIST + playlist.id,
                    title = playlist.name,
                    subtitle = "$availableCount tracks",
                    mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                    iconRes = R.drawable.ic_tab_playlists,
                    artworkProvider = artworkProvider
                )
            )
        }

        items.add(
            browsableFolderItem(
                mediaId = PREFIX_PLAYLIST + SMART_PLAYLIST_RECENT,
                title = "Recently Added",
                subtitle = "${visibleSongs.size} tracks",
                mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                iconRes = R.drawable.ic_tab_playlists,
                artworkProvider = artworkProvider
            )
        )

        items.add(
            browsableFolderItem(
                mediaId = PREFIX_PLAYLIST + SMART_PLAYLIST_ALL,
                title = "All Music",
                subtitle = "${visibleSongs.size} tracks",
                mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                iconRes = R.drawable.ic_tab_songs,
                artworkProvider = artworkProvider
            )
        )

        return items
    }

    fun folderSongItems(
        encodedFolderPath: String,
        songs: List<Song>,
        artworkProvider: AutoArtworkProvider? = null
    ): List<MediaItem> {
        if (songs.isEmpty()) return emptyList()
        return buildList {
            add(playAllItem(PLAY_FOLDER_ALL_PREFIX + encodedFolderPath, songs.size, artworkProvider))
            songs.forEach { song ->
                add(songToMediaItem(song, "${PLAY_FOLDER_PREFIX}$encodedFolderPath:${song.id}"))
            }
        }
    }

    fun albumSongItems(
        encodedAlbumName: String,
        songs: List<Song>,
        artworkProvider: AutoArtworkProvider? = null
    ): List<MediaItem> {
        if (songs.isEmpty()) return emptyList()
        return buildList {
            add(playAllItem(PLAY_ALBUM_ALL_PREFIX + encodedAlbumName, songs.size, artworkProvider))
            songs.forEach { song ->
                add(songToMediaItem(song, "${PLAY_ALBUM_PREFIX}$encodedAlbumName:${song.id}"))
            }
        }
    }

    fun artistSongItems(
        encodedArtistName: String,
        songs: List<Song>,
        artworkProvider: AutoArtworkProvider? = null
    ): List<MediaItem> {
        if (songs.isEmpty()) return emptyList()
        return buildList {
            add(playAllItem(PLAY_ARTIST_ALL_PREFIX + encodedArtistName, songs.size, artworkProvider))
            songs.forEach { song ->
                add(songToMediaItem(song, "${PLAY_ARTIST_PREFIX}$encodedArtistName:${song.id}"))
            }
        }
    }

    fun allSongItems(
        songs: List<Song>,
        artworkProvider: AutoArtworkProvider? = null
    ): List<MediaItem> {
        if (songs.isEmpty()) return emptyList()
        return buildList {
            add(playAllItem(PLAY_ALL_SONGS_ID, songs.size, artworkProvider))
            songs.forEach { song ->
                add(songToMediaItem(song, PLAY_ALL_PREFIX + song.id))
            }
        }
    }

    fun playlistSongItems(
        playlistKey: String,
        songs: List<Song>,
        artworkProvider: AutoArtworkProvider? = null
    ): List<MediaItem> {
        if (songs.isEmpty()) return emptyList()
        return buildList {
            add(playAllItem(PLAY_PLAYLIST_ALL_PREFIX + playlistKey, songs.size, artworkProvider))
            songs.forEach { song ->
                add(songToMediaItem(song, "${PLAY_PLAYLIST_PREFIX}$playlistKey:${song.id}"))
            }
        }
    }

    fun equalizerItems(
        eqState: EqualizerState,
        discoState: DiscoState = DiscoState(),
        artworkProvider: AutoArtworkProvider? = null
    ): List<MediaItem> {
        val items = mutableListOf<MediaItem>()

        val discoToggleMeta = MediaMetadata.Builder()
            .setTitle(if (discoState.enabled) "Disco Effects: On" else "Disco Effects: Off")
            .setSubtitle("${discoState.style.displayName} • ${discoState.intensity.displayName}")
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        artworkProvider?.pngBytes(
            if (discoState.enabled) R.drawable.ic_disco_on else R.drawable.ic_disco_off
        )?.let {
            discoToggleMeta.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        items.add(
            MediaItem.Builder()
                .setMediaId(DISCO_TOGGLE_ID)
                .setMediaMetadata(discoToggleMeta.build())
                .build()
        )

        val discoStyleMeta = MediaMetadata.Builder()
            .setTitle("Disco Style: ${discoState.style.displayName}")
            .setSubtitle("Tap to switch visual style")
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        artworkProvider?.pngBytes(R.drawable.ic_disco_on)?.let {
            discoStyleMeta.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        items.add(
            MediaItem.Builder()
                .setMediaId(DISCO_STYLE_CYCLE_ID)
                .setMediaMetadata(discoStyleMeta.build())
                .build()
        )

        val discoIntensityMeta = MediaMetadata.Builder()
            .setTitle("Disco Intensity: ${discoState.intensity.displayName}")
            .setSubtitle("Tap for Ambient (smooth) or Party")
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        artworkProvider?.pngBytes(
            if (discoState.enabled) R.drawable.ic_disco_on else R.drawable.ic_disco_off
        )?.let {
            discoIntensityMeta.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        items.add(
            MediaItem.Builder()
                .setMediaId(DISCO_INTENSITY_TOGGLE_ID)
                .setMediaMetadata(discoIntensityMeta.build())
                .build()
        )

        val toggleMeta = MediaMetadata.Builder()
            .setTitle(if (eqState.enabled) "Equalizer: On" else "Equalizer: Off")
            .setSubtitle("Tap to toggle (${eqState.activePresetName})")
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        artworkProvider?.pngBytes(AutoIconResolver.eqIconRes(eqState.enabled, eqState.activePresetId))?.let {
            toggleMeta.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        items.add(
            MediaItem.Builder()
                .setMediaId(EQ_TOGGLE_ID)
                .setMediaMetadata(toggleMeta.build())
                .build()
        )
        eqState.presets.forEach { preset ->
            val isActive = eqState.enabled && eqState.activePresetId == preset.id
            val presetMeta = MediaMetadata.Builder()
                .setTitle(preset.name)
                .setSubtitle(if (isActive) "Active" else "Tap to apply")
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            artworkProvider?.pngBytes(AutoIconResolver.eqIconRes(true, preset.id))?.let {
                presetMeta.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            }
            items.add(
                MediaItem.Builder()
                    .setMediaId(PREFIX_EQ_PRESET + preset.id)
                    .setMediaMetadata(presetMeta.build())
                    .build()
            )
        }
        return items
    }

    fun songToMediaItem(song: Song, customMediaId: String = SONG_PREFIX + song.id): MediaItem {
        val extras = Bundle().apply {
            putLong(EXTRA_SONG_ID, song.id)
        }
        return MediaItem.Builder()
            .setMediaId(customMediaId)
            .setUri(song.contentUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setArtworkUri(song.albumArtUri)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    fun extractSongId(mediaItem: MediaItem): Long? {
        val fromExtras = mediaItem.mediaMetadata.extras?.getLong(EXTRA_SONG_ID, -1L)
        if (fromExtras != null && fromExtras > 0L) return fromExtras
        val id = mediaItem.mediaId
        return when {
            id.startsWith(SONG_PREFIX) -> id.removePrefix(SONG_PREFIX).toLongOrNull()
            id.startsWith(PLAY_ALL_PREFIX) -> id.removePrefix(PLAY_ALL_PREFIX).toLongOrNull()
            id.startsWith(PLAY_FOLDER_PREFIX) -> id.substringAfterLast(':').toLongOrNull()
            id.startsWith(PLAY_ALBUM_PREFIX) -> id.substringAfterLast(':').toLongOrNull()
            id.startsWith(PLAY_ARTIST_PREFIX) -> id.substringAfterLast(':').toLongOrNull()
            id.startsWith(PLAY_PLAYLIST_PREFIX) -> id.substringAfterLast(':').toLongOrNull()
            else -> id.toLongOrNull()
        }
    }

    fun resolvePlaylistKey(mediaId: String): String? {
        return when {
            mediaId.startsWith(PREFIX_PLAYLIST) -> mediaId.removePrefix(PREFIX_PLAYLIST)
            mediaId.startsWith(PLAY_PLAYLIST_ALL_PREFIX) -> mediaId.removePrefix(PLAY_PLAYLIST_ALL_PREFIX)
            mediaId.startsWith(PLAY_PLAYLIST_PREFIX) -> {
                val payload = mediaId.removePrefix(PLAY_PLAYLIST_PREFIX)
                payload.substringBefore(':', missingDelimiterValue = "").ifEmpty { null }
            }
            else -> null
        }
    }

    fun isKnownBrowsableNode(mediaId: String): Boolean {
        return mediaId == ROOT_ID ||
            mediaId == RECENT_ROOT_ID ||
            mediaId == TAB_LIBRARY ||
            mediaId == TAB_FOLDERS ||
            mediaId == TAB_PLAYLISTS ||
            mediaId == TAB_EQUALIZER ||
            mediaId == CAT_FOLDERS ||
            mediaId == CAT_ALBUMS ||
            mediaId == CAT_ARTISTS ||
            mediaId == CAT_PLAYLISTS ||
            mediaId == CAT_ALL_SONGS ||
            mediaId.startsWith(PREFIX_FOLDER) ||
            mediaId.startsWith(PREFIX_ALBUM) ||
            mediaId.startsWith(PREFIX_ARTIST) ||
            mediaId.startsWith(PREFIX_PLAYLIST)
    }

    fun <T> paginateItems(items: List<T>, page: Int, pageSize: Int): List<T> {
        if (page < 0 || pageSize <= 0) return items
        if (page == 0 && pageSize >= items.size) return items
        val fromIndex = page.toLong() * pageSize.toLong()
        if (fromIndex >= items.size.toLong()) return emptyList()
        val toIndex = (fromIndex + pageSize.toLong()).coerceAtMost(items.size.toLong()).toInt()
        return items.subList(fromIndex.toInt(), toIndex)
    }

    private fun playAllItem(
        mediaId: String,
        trackCount: Int,
        artworkProvider: AutoArtworkProvider?
    ): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle("Play All")
            .setSubtitle("$trackCount tracks")
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        artworkProvider?.pngBytes(R.drawable.ic_play_all)?.let {
            meta.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(meta.build())
            .build()
    }

    private fun browsableFolderItem(
        mediaId: String,
        title: String,
        subtitle: String?,
        mediaType: Int,
        @DrawableRes iconRes: Int,
        artworkProvider: AutoArtworkProvider?
    ): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
        if (!subtitle.isNullOrBlank()) {
            meta.setSubtitle(subtitle)
        }
        artworkProvider?.pngBytes(iconRes)?.let {
            meta.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(meta.build())
            .build()
    }
}
