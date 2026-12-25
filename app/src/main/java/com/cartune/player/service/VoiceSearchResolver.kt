package com.cartune.player.service

import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import com.cartune.player.data.local.prefs.LastQueueSnapshot
import com.cartune.player.data.model.Playlist
import com.cartune.player.data.model.Song

data class ResolvedQueue(
    val songs: List<Song>,
    val startIndex: Int,
    val startPositionMs: Long,
    val mediaIdPrefix: String,
    val sourceKey: String,
    val sourceLabel: String
)

object VoiceSearchResolver {

    private val GENERIC_RESUME_QUERIES = setOf(
        "",
        "music",
        "my music",
        "songs",
        "my songs",
        "playlist",
        "my playlist",
        "last playlist",
        "resume",
        "continue",
        "vibecast",
        "vibecast player",
        "cartune"
    )

    private val FAVORITE_ALIASES = setOf(
        "favor",
        "favor list",
        "favorite",
        "favorites",
        "favorite list",
        "favorite songs",
        "favourite",
        "favourites",
        "liked",
        "liked songs"
    )

    private val RECENT_ALIASES = setOf(
        "recent",
        "recently added",
        "recent songs",
        "latest",
        "new music"
    )

    private val ALL_MUSIC_ALIASES = setOf(
        "all",
        "all music",
        "all songs",
        "library",
        "everything"
    )

    fun inferSourceKey(mediaId: String): String {
        return when {
            mediaId.startsWith(MediaBrowseTree.PLAY_PLAYLIST_PREFIX) -> {
                val payload = mediaId.removePrefix(MediaBrowseTree.PLAY_PLAYLIST_PREFIX)
                val key = payload.substringBefore(':', missingDelimiterValue = "")
                if (key.isNotEmpty()) "${MediaBrowseTree.PREFIX_PLAYLIST}$key" else "custom"
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_FOLDER_PREFIX) -> {
                val payload = mediaId.removePrefix(MediaBrowseTree.PLAY_FOLDER_PREFIX)
                val encodedFolder = payload.substringBeforeLast(':', missingDelimiterValue = "")
                if (encodedFolder.isNotEmpty()) "${MediaBrowseTree.PREFIX_FOLDER}$encodedFolder" else "custom"
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_ALBUM_PREFIX) -> {
                val payload = mediaId.removePrefix(MediaBrowseTree.PLAY_ALBUM_PREFIX)
                val encodedAlbum = payload.substringBeforeLast(':', missingDelimiterValue = "")
                if (encodedAlbum.isNotEmpty()) "${MediaBrowseTree.PREFIX_ALBUM}$encodedAlbum" else "custom"
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_ARTIST_PREFIX) -> {
                val payload = mediaId.removePrefix(MediaBrowseTree.PLAY_ARTIST_PREFIX)
                val encodedArtist = payload.substringBeforeLast(':', missingDelimiterValue = "")
                if (encodedArtist.isNotEmpty()) "${MediaBrowseTree.PREFIX_ARTIST}$encodedArtist" else "custom"
            }
            mediaId.startsWith(MediaBrowseTree.PLAY_ALL_PREFIX) -> {
                "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_ALL}"
            }
            else -> "custom"
        }
    }

    fun resolveSourceLabel(
        sourceKey: String,
        playlists: List<Playlist>,
        visibleSongs: List<Song>
    ): String {
        return when {
            sourceKey == "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_FAVORITES}" -> "Favor list"
            sourceKey == "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_RECENT}" -> "Recently Added"
            sourceKey == "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_ALL}" -> "All Music"
            sourceKey.startsWith(MediaBrowseTree.PREFIX_PLAYLIST) -> {
                val id = sourceKey.removePrefix(MediaBrowseTree.PREFIX_PLAYLIST).toLongOrNull()
                playlists.firstOrNull { it.id == id }?.name ?: "Playlist"
            }
            sourceKey.startsWith(MediaBrowseTree.PREFIX_FOLDER) -> {
                val decoded = safeDecode(sourceKey.removePrefix(MediaBrowseTree.PREFIX_FOLDER))
                visibleSongs.firstOrNull { it.folderPath == decoded }?.folderName
                    ?: decoded.substringAfterLast('/').ifBlank { "Folder" }
            }
            sourceKey.startsWith(MediaBrowseTree.PREFIX_ALBUM) -> {
                safeDecode(sourceKey.removePrefix(MediaBrowseTree.PREFIX_ALBUM)).ifBlank { "Album" }
            }
            sourceKey.startsWith(MediaBrowseTree.PREFIX_ARTIST) -> {
                safeDecode(sourceKey.removePrefix(MediaBrowseTree.PREFIX_ARTIST)).ifBlank { "Artist" }
            }
            else -> "Last Queue"
        }
    }

    fun resolveRestoredQueue(
        saved: LastQueueSnapshot,
        visibleSongs: List<Song>,
        playlists: List<Playlist>,
        favoriteSongIdsOrdered: List<Long>
    ): ResolvedQueue? {
        if (visibleSongs.isEmpty()) return null

        val songsById = visibleSongs.associateBy { it.id }

        // 1) Prefer dynamic resolution from the saved source so playlist/folder updates are reflected.
        val sourceResolved = resolveSongsForSourceKey(
            sourceKey = saved.sourceKey,
            visibleSongs = visibleSongs,
            playlists = playlists,
            favoriteSongIdsOrdered = favoriteSongIdsOrdered,
            songsById = songsById
        )

        val resolvedSongs: List<Song>
        val mediaIdPrefix: String
        val sourceKey: String
        val sourceLabel: String

        if (sourceResolved != null && sourceResolved.first.isNotEmpty()) {
            resolvedSongs = sourceResolved.first
            mediaIdPrefix = sourceResolved.second
            sourceKey = saved.sourceKey
            sourceLabel = saved.sourceLabel.ifBlank {
                resolveSourceLabel(saved.sourceKey, playlists, visibleSongs)
            }
        } else {
            // 2) Fall back to the saved explicit song ID order (e.g., custom queue or deleted playlist).
            val savedMatched = saved.songIds.mapNotNull { songsById[it] }
            if (savedMatched.isNotEmpty()) {
                resolvedSongs = savedMatched
                mediaIdPrefix = MediaBrowseTree.SONG_PREFIX
                sourceKey = "custom"
                sourceLabel = saved.sourceLabel.ifBlank { "Last Queue" }
            } else {
                // 3) First-ever launch or all previous songs removed: default to All Music.
                resolvedSongs = visibleSongs
                mediaIdPrefix = MediaBrowseTree.PLAY_ALL_PREFIX
                sourceKey = "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_ALL}"
                sourceLabel = "All Music"
            }
        }

        val matchedIndex = if (saved.currentSongId > 0L) {
            resolvedSongs.indexOfFirst { it.id == saved.currentSongId }
        } else {
            -1
        }
        val startIndex = if (matchedIndex >= 0) matchedIndex else 0
        val currentSong = resolvedSongs[startIndex]
        val safePositionMs = if (matchedIndex >= 0) {
            val rawPos = saved.positionMs.coerceAtLeast(0L)
            if (currentSong.durationMs > 0L && rawPos >= (currentSong.durationMs - 2000L).coerceAtLeast(0L)) {
                0L
            } else {
                rawPos
            }
        } else {
            0L
        }

        return ResolvedQueue(
            songs = resolvedSongs,
            startIndex = startIndex,
            startPositionMs = safePositionMs,
            mediaIdPrefix = mediaIdPrefix,
            sourceKey = sourceKey,
            sourceLabel = sourceLabel
        )
    }

    fun resolveVoiceSearch(
        query: String?,
        extras: Bundle?,
        visibleSongs: List<Song>,
        playlists: List<Playlist>,
        favoriteSongIdsOrdered: List<Long>,
        lastQueue: ResolvedQueue?
    ): ResolvedQueue? {
        if (visibleSongs.isEmpty()) return null

        val normalizedQuery = normalizeQuery(query)
        val extraPlaylist = normalizeQuery(extras?.getString(MediaStore.EXTRA_MEDIA_PLAYLIST))
        val extraArtist = normalizeQuery(extras?.getString(MediaStore.EXTRA_MEDIA_ARTIST))
        val extraAlbum = normalizeQuery(extras?.getString(MediaStore.EXTRA_MEDIA_ALBUM))
        val extraTitle = normalizeQuery(extras?.getString(MediaStore.EXTRA_MEDIA_TITLE))

        val songsById = visibleSongs.associateBy { it.id }

        // Generic/empty voice request -> resume last playlist (or All Music fallback).
        val noStructuredExtras = extraPlaylist.isEmpty() && extraArtist.isEmpty() &&
            extraAlbum.isEmpty() && extraTitle.isEmpty()
        if (noStructuredExtras && normalizedQuery in GENERIC_RESUME_QUERIES) {
            return lastQueue ?: defaultAllMusicQueue(visibleSongs)
        }

        // 1) Explicit playlist extra from Assistant.
        if (extraPlaylist.isNotEmpty()) {
            matchPlaylistQueue(extraPlaylist, visibleSongs, playlists, favoriteSongIdsOrdered, songsById)
                ?.let { return it }
        }

        // 2) Structured artist / album / title extras from Assistant.
        if (extraArtist.isNotEmpty()) {
            val matched = matchArtistQueue(extraArtist, visibleSongs)
            if (matched != null) return matched
        }
        if (extraAlbum.isNotEmpty()) {
            val matched = matchAlbumQueue(extraAlbum, visibleSongs)
            if (matched != null) return matched
        }
        if (extraTitle.isNotEmpty()) {
            val matched = matchSongQueue(extraTitle, visibleSongs)
            if (matched != null) return matched
        }

        // 3) Free-text query matching: playlist -> folder -> artist -> album -> song.
        if (normalizedQuery.isNotEmpty()) {
            matchPlaylistQueue(normalizedQuery, visibleSongs, playlists, favoriteSongIdsOrdered, songsById)
                ?.let { return it }

            val strippedPlaylist = stripPlaylistSuffix(normalizedQuery)
            if (strippedPlaylist != normalizedQuery && strippedPlaylist.isNotEmpty()) {
                matchPlaylistQueue(strippedPlaylist, visibleSongs, playlists, favoriteSongIdsOrdered, songsById)
                    ?.let { return it }
            }

            matchFolderQueue(normalizedQuery, visibleSongs)?.let { return it }
            matchArtistQueue(normalizedQuery, visibleSongs)?.let { return it }
            matchAlbumQueue(normalizedQuery, visibleSongs)?.let { return it }
            matchSongQueue(normalizedQuery, visibleSongs)?.let { return it }
        }

        // Fallback so voice control always plays music instead of silently failing.
        return lastQueue ?: defaultAllMusicQueue(visibleSongs)
    }

    private fun resolveSongsForSourceKey(
        sourceKey: String,
        visibleSongs: List<Song>,
        playlists: List<Playlist>,
        favoriteSongIdsOrdered: List<Long>,
        songsById: Map<Long, Song>
    ): Pair<List<Song>, String>? {
        return when {
            sourceKey == "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_FAVORITES}" -> {
                val songs = favoriteSongIdsOrdered.mapNotNull { songsById[it] }
                songs to "${MediaBrowseTree.PLAY_PLAYLIST_PREFIX}${MediaBrowseTree.SMART_PLAYLIST_FAVORITES}:"
            }
            sourceKey == "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_RECENT}" -> {
                val songs = visibleSongs.sortedByDescending { it.dateAdded }
                songs to "${MediaBrowseTree.PLAY_PLAYLIST_PREFIX}${MediaBrowseTree.SMART_PLAYLIST_RECENT}:"
            }
            sourceKey == "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_ALL}" -> {
                visibleSongs to "${MediaBrowseTree.PLAY_PLAYLIST_PREFIX}${MediaBrowseTree.SMART_PLAYLIST_ALL}:"
            }
            sourceKey.startsWith(MediaBrowseTree.PREFIX_PLAYLIST) -> {
                val playlistId = sourceKey.removePrefix(MediaBrowseTree.PREFIX_PLAYLIST).toLongOrNull()
                    ?: return null
                val playlist = playlists.firstOrNull { it.id == playlistId } ?: return null
                val songs = playlist.songIds.mapNotNull { songsById[it] }
                songs to "${MediaBrowseTree.PLAY_PLAYLIST_PREFIX}$playlistId:"
            }
            sourceKey.startsWith(MediaBrowseTree.PREFIX_FOLDER) -> {
                val encoded = sourceKey.removePrefix(MediaBrowseTree.PREFIX_FOLDER)
                val folderPath = safeDecode(encoded)
                val songs = visibleSongs.filter { it.folderPath == folderPath }
                songs to "${MediaBrowseTree.PLAY_FOLDER_PREFIX}$encoded:"
            }
            sourceKey.startsWith(MediaBrowseTree.PREFIX_ALBUM) -> {
                val encoded = sourceKey.removePrefix(MediaBrowseTree.PREFIX_ALBUM)
                val albumName = safeDecode(encoded)
                val songs = visibleSongs.filter { it.album == albumName }
                songs to "${MediaBrowseTree.PLAY_ALBUM_PREFIX}$encoded:"
            }
            sourceKey.startsWith(MediaBrowseTree.PREFIX_ARTIST) -> {
                val encoded = sourceKey.removePrefix(MediaBrowseTree.PREFIX_ARTIST)
                val artistName = safeDecode(encoded)
                val songs = visibleSongs.filter { it.artist == artistName }
                songs to "${MediaBrowseTree.PLAY_ARTIST_PREFIX}$encoded:"
            }
            else -> null
        }
    }

    private fun matchPlaylistQueue(
        query: String,
        visibleSongs: List<Song>,
        playlists: List<Playlist>,
        favoriteSongIdsOrdered: List<Long>,
        songsById: Map<Long, Song>
    ): ResolvedQueue? {
        if (query in FAVORITE_ALIASES) {
            val favSongs = favoriteSongIdsOrdered.mapNotNull { songsById[it] }
            if (favSongs.isNotEmpty()) {
                return ResolvedQueue(
                    songs = favSongs,
                    startIndex = 0,
                    startPositionMs = 0L,
                    mediaIdPrefix = "${MediaBrowseTree.PLAY_PLAYLIST_PREFIX}${MediaBrowseTree.SMART_PLAYLIST_FAVORITES}:",
                    sourceKey = "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_FAVORITES}",
                    sourceLabel = "Favor list"
                )
            }
        }
        if (query in RECENT_ALIASES) {
            return ResolvedQueue(
                songs = visibleSongs.sortedByDescending { it.dateAdded },
                startIndex = 0,
                startPositionMs = 0L,
                mediaIdPrefix = "${MediaBrowseTree.PLAY_PLAYLIST_PREFIX}${MediaBrowseTree.SMART_PLAYLIST_RECENT}:",
                sourceKey = "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_RECENT}",
                sourceLabel = "Recently Added"
            )
        }
        if (query in ALL_MUSIC_ALIASES) {
            return defaultAllMusicQueue(visibleSongs)
        }

        val matchedPlaylist = playlists.firstOrNull { it.name.trim().lowercase() == query }
            ?: playlists.firstOrNull { it.name.trim().lowercase().startsWith(query) }
            ?: playlists.firstOrNull { it.name.trim().lowercase().contains(query) }
            ?: return null
        val playlistSongs = matchedPlaylist.songIds.mapNotNull { songsById[it] }
        if (playlistSongs.isEmpty()) return null
        return ResolvedQueue(
            songs = playlistSongs,
            startIndex = 0,
            startPositionMs = 0L,
            mediaIdPrefix = "${MediaBrowseTree.PLAY_PLAYLIST_PREFIX}${matchedPlaylist.id}:",
            sourceKey = "${MediaBrowseTree.PREFIX_PLAYLIST}${matchedPlaylist.id}",
            sourceLabel = matchedPlaylist.name
        )
    }

    private fun matchFolderQueue(query: String, visibleSongs: List<Song>): ResolvedQueue? {
        val folders = visibleSongs.groupBy { it.folderPath }
        val match = folders.entries.firstOrNull { (_, list) ->
            list.first().folderName.trim().lowercase() == query
        } ?: folders.entries.firstOrNull { (_, list) ->
            list.first().folderName.trim().lowercase().contains(query)
        } ?: return null
        val encoded = safeEncode(match.key)
        return ResolvedQueue(
            songs = match.value,
            startIndex = 0,
            startPositionMs = 0L,
            mediaIdPrefix = "${MediaBrowseTree.PLAY_FOLDER_PREFIX}$encoded:",
            sourceKey = "${MediaBrowseTree.PREFIX_FOLDER}$encoded",
            sourceLabel = match.value.first().folderName
        )
    }

    private fun matchArtistQueue(query: String, visibleSongs: List<Song>): ResolvedQueue? {
        val groups = MediaBrowseTree.groupByArtist(visibleSongs)
        val match = groups.firstOrNull { it.name.trim().lowercase() == query }
            ?: groups.firstOrNull { it.name.trim().lowercase().startsWith(query) }
            ?: groups.firstOrNull { it.name.trim().lowercase().contains(query) }
            ?: return null
        val encoded = safeEncode(match.name)
        return ResolvedQueue(
            songs = match.songs,
            startIndex = 0,
            startPositionMs = 0L,
            mediaIdPrefix = "${MediaBrowseTree.PLAY_ARTIST_PREFIX}$encoded:",
            sourceKey = "${MediaBrowseTree.PREFIX_ARTIST}$encoded",
            sourceLabel = match.name
        )
    }

    private fun matchAlbumQueue(query: String, visibleSongs: List<Song>): ResolvedQueue? {
        val groups = MediaBrowseTree.groupByAlbum(visibleSongs)
        val match = groups.firstOrNull { it.name.trim().lowercase() == query }
            ?: groups.firstOrNull { it.name.trim().lowercase().startsWith(query) }
            ?: groups.firstOrNull { it.name.trim().lowercase().contains(query) }
            ?: return null
        val encoded = safeEncode(match.name)
        return ResolvedQueue(
            songs = match.songs,
            startIndex = 0,
            startPositionMs = 0L,
            mediaIdPrefix = "${MediaBrowseTree.PLAY_ALBUM_PREFIX}$encoded:",
            sourceKey = "${MediaBrowseTree.PREFIX_ALBUM}$encoded",
            sourceLabel = match.name
        )
    }

    private fun matchSongQueue(query: String, visibleSongs: List<Song>): ResolvedQueue? {
        val idx = visibleSongs.indexOfFirst { it.title.trim().lowercase() == query }
            .takeIf { it >= 0 }
            ?: visibleSongs.indexOfFirst { it.title.trim().lowercase().contains(query) }
                .takeIf { it >= 0 }
            ?: visibleSongs.indexOfFirst {
                it.artist.lowercase().contains(query) ||
                    it.album.lowercase().contains(query) ||
                    it.folderName.lowercase().contains(query)
            }
        if (idx < 0) return null
        return ResolvedQueue(
            songs = visibleSongs,
            startIndex = idx,
            startPositionMs = 0L,
            mediaIdPrefix = MediaBrowseTree.PLAY_ALL_PREFIX,
            sourceKey = "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_ALL}",
            sourceLabel = "All Music"
        )
    }

    private fun defaultAllMusicQueue(visibleSongs: List<Song>): ResolvedQueue {
        return ResolvedQueue(
            songs = visibleSongs,
            startIndex = 0,
            startPositionMs = 0L,
            mediaIdPrefix = MediaBrowseTree.PLAY_ALL_PREFIX,
            sourceKey = "${MediaBrowseTree.PREFIX_PLAYLIST}${MediaBrowseTree.SMART_PLAYLIST_ALL}",
            sourceLabel = "All Music"
        )
    }

    private fun normalizeQuery(raw: String?): String = raw?.trim()?.lowercase().orEmpty()

    private fun stripPlaylistSuffix(query: String): String {
        return query
            .removePrefix("my ")
            .removePrefix("the ")
            .removeSuffix(" playlist")
            .trim()
    }

    private fun safeEncode(value: String): String {
        return runCatching { Uri.encode(value) }.getOrNull() ?: value
    }

    private fun safeDecode(value: String): String {
        return runCatching { Uri.decode(value) }.getOrNull() ?: value
    }
}
