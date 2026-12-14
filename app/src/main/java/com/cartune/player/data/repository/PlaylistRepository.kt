package com.cartune.player.data.repository

import com.cartune.player.data.local.db.PlaylistDao
import com.cartune.player.data.local.db.PlaylistEntity
import com.cartune.player.data.model.Playlist
import com.cartune.player.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class PlaylistRepository(
    private val playlistDao: PlaylistDao,
    private val localMusicRepository: LocalMusicRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val playlists: StateFlow<List<Playlist>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllPlaylistSongs()
    ) { entities, songRefs ->
        val refsByPlaylist = songRefs.groupBy { it.playlistId }
        entities.map { entity ->
            val ids = refsByPlaylist[entity.id]
                ?.sortedBy { it.position }
                ?.map { it.songId }
                ?: emptyList()
            Playlist(
                id = entity.id,
                name = entity.name,
                songIds = ids
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    suspend fun createPlaylist(name: String): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1L
        return playlistDao.insertPlaylist(PlaylistEntity(name = trimmed))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        playlistDao.renamePlaylist(playlistId, trimmed)
    }

    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deleteAllSongsFromPlaylist(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun addSongsToPlaylist(playlistId: Long, songIds: List<Long>) {
        if (songIds.isEmpty()) return
        val existing = playlistDao.getSongsForPlaylist(playlistId)
            .sortedBy { it.position }
            .map { it.songId }
        val merged = (existing + songIds).distinct()
        playlistDao.replacePlaylistSongs(playlistId, merged)
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        playlistDao.removeSongFromPlaylist(playlistId, songId)
        val remaining = playlistDao.getSongsForPlaylist(playlistId)
            .sortedBy { it.position }
            .map { it.songId }
        playlistDao.replacePlaylistSongs(playlistId, remaining)
    }

    suspend fun moveSongInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val current = playlistDao.getSongsForPlaylist(playlistId)
            .sortedBy { it.position }
            .map { it.songId }
            .toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        playlistDao.replacePlaylistSongs(playlistId, current)
    }

    suspend fun removeSongsEverywhere(songIds: List<Long>) {
        if (songIds.isNotEmpty()) {
            playlistDao.removeSongsEverywhere(songIds)
        }
    }

    fun getSongsForPlaylist(playlistId: Long): List<Song> {
        val playlist = playlists.value.firstOrNull { it.id == playlistId } ?: return emptyList()
        val songsById = localMusicRepository.getVisibleSongsSnapshot().associateBy { it.id }
        return playlist.songIds.mapNotNull { songsById[it] }
    }

    suspend fun getPlaylistsSnapshot(): List<Playlist> {
        val entities = playlistDao.getAllPlaylistsOnce()
        val songRefs = playlistDao.getAllPlaylistSongsOnce()
        val refsByPlaylist = songRefs.groupBy { it.playlistId }
        return entities.map { entity ->
            val ids = refsByPlaylist[entity.id]
                ?.sortedBy { it.position }
                ?.map { it.songId }
                ?: emptyList()
            Playlist(
                id = entity.id,
                name = entity.name,
                songIds = ids
            )
        }
    }

    suspend fun getSongsForPlaylistSnapshot(playlistId: Long): List<Song> {
        val refs = playlistDao.getSongsForPlaylist(playlistId).sortedBy { it.position }
        val songsById = localMusicRepository.getVisibleSongsSnapshot().associateBy { it.id }
        return refs.mapNotNull { songsById[it.songId] }
    }
}
