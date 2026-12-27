package com.cartune.player.ui

import android.app.Application
import android.content.ComponentName
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.cartune.player.CarTuneApplication
import com.cartune.player.audio.AudioBeatAnalyzer
import com.cartune.player.cast.CastUiState
import com.cartune.player.data.model.DiscoState
import com.cartune.player.data.model.DiscoStyle
import com.cartune.player.data.model.EqualizerState
import com.cartune.player.data.model.MusicFolder
import com.cartune.player.data.model.Playlist
import com.cartune.player.data.model.Song
import com.cartune.player.data.repository.FileOpResult
import com.cartune.player.data.repository.PendingFileAction
import com.cartune.player.data.repository.PlaybackLogic
import com.cartune.player.service.MediaBrowseTree
import com.cartune.player.service.PlaybackService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val currentSong: Song? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val shuffleEnabled: Boolean = false,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as CarTuneApplication).container
    private val localMusicRepository = container.localMusicRepository
    private val playlistRepository = container.playlistRepository
    private val favoriteRepository = container.favoriteRepository
    private val equalizerRepository = container.equalizerRepository
    private val discoRepository = container.discoRepository
    private val fileOperationsManager = container.fileOperationsManager

    val visibleSongs: StateFlow<List<Song>> = localMusicRepository.visibleSongs
    val allSongs: StateFlow<List<Song>> = localMusicRepository.allSongs
    val allFolders: StateFlow<List<MusicFolder>> = localMusicRepository.allFolders
    val visibleFolders: StateFlow<List<MusicFolder>> = localMusicRepository.visibleFolders
    val minDurationSec: StateFlow<Int> = localMusicRepository.minDurationSec
    val autoVolumePercent: StateFlow<Int> = container.autoVolumePercent
    val isAndroidAutoConnected: StateFlow<Boolean> = container.isAndroidAutoConnected
    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
    val favoriteSongIds: StateFlow<Set<Long>> = favoriteRepository.favoriteSongIds
    val favoriteSongIdsOrdered: StateFlow<List<Long>> = favoriteRepository.favoriteSongIdsOrdered
    val equalizerState: StateFlow<EqualizerState> = equalizerRepository.state
    val discoState: StateFlow<DiscoState> = discoRepository.state
    val audioBeatAnalyzer: AudioBeatAnalyzer = container.audioBeatAnalyzer
    val castState: StateFlow<CastUiState> = container.castManager.castState
    val isScanning: StateFlow<Boolean> = localMusicRepository.isScanning

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _consentRequests = MutableSharedFlow<IntentSender>(extraBufferCapacity = 4)
    val consentRequests: SharedFlow<IntentSender> = _consentRequests.asSharedFlow()

    private var controller: MediaController? = null
    private var pendingFileAction: PendingFileAction? = null

    init {
        connectController()
        startPositionTicker()
        observeLibraryForQueueRefresh()
    }

    private fun connectController() {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
                val mediaController = MediaController.Builder(app, token).buildAsync().await()
                controller = mediaController
                mediaController.addListener(playerListener)
                syncPlaybackStateFromController()
            } catch (e: Exception) {
                _snackbarMessages.tryEmit("Failed to connect playback service: ${e.message}")
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncPlaybackStateFromController()
        }
    }

    private fun startPositionTicker() {
        viewModelScope.launch {
            while (isActive) {
                val c = controller
                if (c != null && c.isPlaying) {
                    _playbackState.update { state ->
                        state.copy(
                            positionMs = c.currentPosition.coerceAtLeast(0L),
                            durationMs = c.duration.takeIf { it > 0 } ?: state.currentSong?.durationMs ?: 0L
                        )
                    }
                }
                delay(400L)
            }
        }
    }

    private fun observeLibraryForQueueRefresh() {
        viewModelScope.launch {
            localMusicRepository.allSongs.collect {
                syncPlaybackStateFromController()
            }
        }
    }

    private fun syncPlaybackStateFromController() {
        val c = controller ?: return
        val count = c.mediaItemCount
        val queueSongs = (0 until count).mapNotNull { idx ->
            val item = c.getMediaItemAt(idx)
            val id = MediaBrowseTree.extractSongId(item) ?: return@mapNotNull null
            localMusicRepository.findSongById(id) ?: Song(
                id = id,
                contentUri = item.localConfiguration?.uri ?: android.net.Uri.EMPTY,
                title = item.mediaMetadata.title?.toString() ?: "Unknown",
                artist = item.mediaMetadata.artist?.toString() ?: "Unknown Artist",
                album = item.mediaMetadata.albumTitle?.toString() ?: "Unknown Album",
                albumId = 0L,
                albumArtUri = item.mediaMetadata.artworkUri,
                durationMs = 0L,
                folderPath = "",
                folderName = "",
                displayName = "",
                dateAdded = 0L,
                sizeBytes = 0L,
                mimeType = ""
            )
        }
        val currentIdx = c.currentMediaItemIndex.takeIf { it in queueSongs.indices } ?: -1
        val currentSong = queueSongs.getOrNull(currentIdx)
        val duration = c.duration.takeIf { it > 0 } ?: currentSong?.durationMs ?: 0L

        _playbackState.value = PlaybackUiState(
            currentSong = currentSong,
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
            repeatMode = c.repeatMode,
            shuffleEnabled = c.shuffleModeEnabled,
            queue = queueSongs,
            currentIndex = currentIdx
        )
    }

    fun refreshLibrary() {
        localMusicRepository.refresh()
    }

    fun playSongs(songs: List<Song>, startIndex: Int = 0) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        val items = songs.map { MediaBrowseTree.songToMediaItem(it) }
        c.setMediaItems(items, safeIndex, 0L)
        c.prepare()
        c.play()
    }

    fun playNext(song: Song) {
        val c = controller ?: return
        val item = MediaBrowseTree.songToMediaItem(song)
        if (c.mediaItemCount == 0) {
            c.setMediaItem(item)
            c.prepare()
            c.play()
        } else {
            val insertIdx = (c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount)
            c.addMediaItem(insertIdx, item)
        }
        _snackbarMessages.tryEmit("Playing next: ${song.title}")
    }

    fun addToQueue(songs: List<Song>) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        val items = songs.map { MediaBrowseTree.songToMediaItem(it) }
        if (c.mediaItemCount == 0) {
            c.setMediaItems(items)
            c.prepare()
            c.play()
        } else {
            c.addMediaItems(items)
        }
        _snackbarMessages.tryEmit(
            if (songs.size == 1) "Added to queue: ${songs[0].title}"
            else "Added ${songs.size} tracks to queue"
        )
    }

    fun jumpToQueueIndex(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.seekToDefaultPosition(index)
        c.play()
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.removeMediaItem(index)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val c = controller ?: return
        if (fromIndex !in 0 until c.mediaItemCount || toIndex !in 0 until c.mediaItemCount) return
        c.moveMediaItem(fromIndex, toIndex)
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE && c.mediaItemCount > 0) {
                c.prepare()
            }
            c.play()
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _playbackState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun skipNext() {
        val c = controller ?: return
        if (c.hasNextMediaItem()) {
            c.seekToNextMediaItem()
        }
    }

    fun skipPrevious() {
        val c = controller ?: return
        if (c.currentPosition > 3000L) {
            c.seekTo(0L)
        } else if (c.hasPreviousMediaItem()) {
            c.seekToPreviousMediaItem()
        } else {
            c.seekTo(0L)
        }
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        c.repeatMode = PlaybackLogic.nextRepeatMode(c.repeatMode)
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun toggleFavorite(songId: Long) {
        viewModelScope.launch {
            val liked = favoriteRepository.toggleFavorite(songId)
            _snackbarMessages.tryEmit(
                if (liked) "Added to Favor list" else "Removed from Favor list"
            )
        }
    }

    fun setFolderExcluded(folderPath: String, excluded: Boolean) {
        viewModelScope.launch {
            localMusicRepository.setFolderExcluded(folderPath, excluded)
            _snackbarMessages.tryEmit(
                if (excluded) "Folder hidden from library" else "Folder restored to library"
            )
        }
    }

    fun setMinDurationSec(seconds: Int) {
        localMusicRepository.setMinDurationSec(seconds)
    }

    fun setAutoVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(
            com.cartune.player.data.local.prefs.PreferencesManager.MIN_AUTO_VOLUME_PERCENT,
            com.cartune.player.data.local.prefs.PreferencesManager.DEFAULT_AUTO_VOLUME_PERCENT
        )
        container.autoVolumePercent.value = clamped
        viewModelScope.launch {
            container.preferencesManager.setAutoVolumePercent(clamped)
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            val id = playlistRepository.createPlaylist(name)
            if (id > 0) {
                _snackbarMessages.tryEmit("Created playlist \"$name\"")
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch {
            playlistRepository.renamePlaylist(playlistId, newName)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            playlistRepository.deletePlaylist(playlistId)
            _snackbarMessages.tryEmit("Playlist deleted")
        }
    }

    fun addSongsToPlaylist(playlistId: Long, songs: List<Song>) {
        viewModelScope.launch {
            playlistRepository.addSongsToPlaylist(playlistId, songs.map { it.id })
            _snackbarMessages.tryEmit("Added ${songs.size} track(s) to playlist")
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            playlistRepository.removeSongFromPlaylist(playlistId, songId)
        }
    }

    fun moveSongInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            playlistRepository.moveSongInPlaylist(playlistId, fromIndex, toIndex)
        }
    }

    fun getPlaylistSongs(playlist: Playlist): List<Song> {
        val byId = visibleSongs.value.associateBy { it.id }
        return playlist.songIds.mapNotNull { byId[it] }
    }

    fun renameSong(song: Song, newBaseName: String) {
        viewModelScope.launch {
            when (val result = fileOperationsManager.requestRename(song, newBaseName)) {
                is FileOpResult.Success -> _snackbarMessages.tryEmit("File renamed")
                is FileOpResult.NeedsUserConsent -> {
                    pendingFileAction = result.pendingAction
                    _consentRequests.tryEmit(result.intentSender)
                }
                is FileOpResult.Error -> _snackbarMessages.tryEmit(result.message)
            }
        }
    }

    fun deleteSongs(songs: List<Song>) {
        viewModelScope.launch {
            when (val result = fileOperationsManager.requestDelete(songs)) {
                is FileOpResult.Success -> {
                    removeDeletedFromPlayerQueue(songs)
                    _snackbarMessages.tryEmit("Deleted ${songs.size} file(s)")
                }
                is FileOpResult.NeedsUserConsent -> {
                    pendingFileAction = result.pendingAction
                    _consentRequests.tryEmit(result.intentSender)
                }
                is FileOpResult.Error -> _snackbarMessages.tryEmit(result.message)
            }
        }
    }

    fun onFileConsentResult(granted: Boolean) {
        val action = pendingFileAction ?: return
        pendingFileAction = null
        if (!granted) {
            _snackbarMessages.tryEmit("Action cancelled")
            return
        }
        viewModelScope.launch {
            val result = when (action) {
                is PendingFileAction.Delete -> {
                    val res = fileOperationsManager.completeDeleteAfterConsent(action.songs)
                    if (res is FileOpResult.Success) {
                        removeDeletedFromPlayerQueue(action.songs)
                        _snackbarMessages.tryEmit("Deleted ${action.songs.size} file(s)")
                    }
                    res
                }
                is PendingFileAction.Rename -> {
                    val res = fileOperationsManager.completeRenameAfterConsent(action.song, action.newBaseName)
                    if (res is FileOpResult.Success) {
                        _snackbarMessages.tryEmit("File renamed")
                    }
                    res
                }
            }
            when (result) {
                is FileOpResult.NeedsUserConsent -> {
                    pendingFileAction = result.pendingAction
                    _consentRequests.tryEmit(result.intentSender)
                }
                is FileOpResult.Error -> _snackbarMessages.tryEmit(result.message)
                FileOpResult.Success -> Unit
            }
        }
    }

    private fun removeDeletedFromPlayerQueue(deletedSongs: List<Song>) {
        val c = controller ?: return
        val deletedIds = deletedSongs.map { it.id }.toSet()
        for (idx in (c.mediaItemCount - 1) downTo 0) {
            val itemId = MediaBrowseTree.extractSongId(c.getMediaItemAt(idx))
            if (itemId != null && itemId in deletedIds) {
                c.removeMediaItem(idx)
            }
        }
    }

    fun setEqEnabled(enabled: Boolean) = equalizerRepository.setEnabled(enabled)
    fun selectEqPreset(presetId: String) = equalizerRepository.selectPreset(presetId)
    fun setEqBandGain(bandIndex: Int, gainDb: Float) = equalizerRepository.setBandGain(bandIndex, gainDb)
    fun setEqPreamp(preampDb: Float) = equalizerRepository.setPreamp(preampDb)
    fun resetEqFlat() = equalizerRepository.resetFlat()
    fun saveCustomEqPreset(name: String) = equalizerRepository.saveCustomPreset(name)
    fun deleteCustomEqPreset(id: String) = equalizerRepository.deleteCustomPreset(id)

    fun toggleDiscoEnabled() = discoRepository.toggleEnabled()
    fun setDiscoStyle(style: DiscoStyle) = discoRepository.setStyle(style)
    fun cycleDiscoStyle() = discoRepository.cycleStyle()
    fun toggleDiscoIntensity() = discoRepository.toggleIntensity()

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}
