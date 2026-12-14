package com.cartune.player.data.repository

import com.cartune.player.data.local.db.FavoriteDao
import com.cartune.player.data.local.db.FavoriteSongEntity
import com.cartune.player.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FavoriteRepository(
    private val favoriteDao: FavoriteDao,
    private val localMusicRepository: LocalMusicRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _favoriteIdsOrdered = MutableStateFlow<List<Long>>(emptyList())
    val favoriteSongIdsOrdered: StateFlow<List<Long>> = _favoriteIdsOrdered.asStateFlow()

    val favoriteSongIds: StateFlow<Set<Long>> = favoriteSongIdsOrdered
        .map { it.toSet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    init {
        scope.launch {
            favoriteDao.observeFavoriteSongIds().collect { ids ->
                _favoriteIdsOrdered.value = ids
            }
        }
    }

    fun isFavorite(songId: Long): Boolean {
        return songId in _favoriteIdsOrdered.value
    }

    suspend fun refreshSnapshot() {
        val ids = withContext(Dispatchers.IO) { favoriteDao.getFavoriteSongIdsOnce() }
        _favoriteIdsOrdered.value = ids
    }

    suspend fun toggleFavorite(songId: Long): Boolean {
        val currentlyLiked = isFavorite(songId)
        return withContext(Dispatchers.IO) {
            if (currentlyLiked) {
                favoriteDao.removeFavorite(songId)
                _favoriteIdsOrdered.value = _favoriteIdsOrdered.value.filterNot { it == songId }
                false
            } else {
                favoriteDao.addFavorite(FavoriteSongEntity(songId = songId))
                _favoriteIdsOrdered.value = listOf(songId) + _favoriteIdsOrdered.value.filterNot { it == songId }
                true
            }
        }
    }

    suspend fun removeSongs(songIds: List<Long>) {
        if (songIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            favoriteDao.removeFavorites(songIds)
            val removed = songIds.toSet()
            _favoriteIdsOrdered.value = _favoriteIdsOrdered.value.filterNot { it in removed }
        }
    }

    suspend fun getFavoriteSongsSnapshot(): List<Song> {
        val ids = withContext(Dispatchers.IO) { favoriteDao.getFavoriteSongIdsOnce() }
        _favoriteIdsOrdered.value = ids
        val byId = localMusicRepository.getVisibleSongsSnapshot().associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }
}
