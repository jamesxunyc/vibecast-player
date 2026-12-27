package com.cartune.player.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.cartune.player.data.local.db.ExcludedFolderDao
import com.cartune.player.data.local.db.ExcludedFolderEntity
import com.cartune.player.data.local.prefs.PreferencesManager
import com.cartune.player.data.model.MusicFolder
import com.cartune.player.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class LocalMusicRepository(
    private val context: Context,
    private val excludedFolderDao: ExcludedFolderDao,
    private val preferencesManager: PreferencesManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _allSongs = MutableStateFlow<List<Song>>(emptyList())
    val allSongs: StateFlow<List<Song>> = _allSongs.asStateFlow()

    private val _excludedSnapshot = MutableStateFlow<Set<String>>(emptySet())
    private val _minDurationSec = MutableStateFlow(0)
    val minDurationSec: StateFlow<Int> = _minDurationSec.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    val excludedFolderPaths: StateFlow<Set<String>> = excludedFolderDao.observeAll()
        .map { list -> list.map { it.folderPath }.toSet().also { _excludedSnapshot.value = it } }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    val allFolders: StateFlow<List<MusicFolder>> = combine(
        _allSongs,
        excludedFolderPaths,
        _minDurationSec
    ) { songs, excluded, minSec ->
        PlaybackLogic.buildFolders(PlaybackLogic.filterByMinDuration(songs, minSec), excluded)
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val visibleSongs: StateFlow<List<Song>> = combine(
        _allSongs,
        excludedFolderPaths,
        _minDurationSec
    ) { songs, excluded, minSec ->
        PlaybackLogic.filterVisibleSongs(PlaybackLogic.filterByMinDuration(songs, minSec), excluded)
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val visibleFolders: StateFlow<List<MusicFolder>> = allFolders
        .map { folders -> folders.filterNot { it.isExcluded } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch {
            _minDurationSec.value = preferencesManager.minDurationSec.first()
        }
    }

    fun setMinDurationSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, PreferencesManager.MAX_MIN_DURATION_SEC)
        _minDurationSec.value = clamped
        scope.launch {
            preferencesManager.setMinDurationSec(clamped)
        }
    }

    fun refresh() {
        scope.launch {
            refreshSuspend()
        }
    }

    suspend fun refreshSuspend() {
        _isScanning.value = true
        try {
            val excluded = withContext(Dispatchers.IO) {
                excludedFolderDao.getAllOnce().map { it.folderPath }.toSet()
            }
            _excludedSnapshot.value = excluded
            _minDurationSec.value = withContext(Dispatchers.IO) {
                preferencesManager.minDurationSec.first()
            }
            val scanned = withContext(Dispatchers.IO) { queryMediaStoreAudio() }
            _allSongs.value = scanned
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun setFolderExcluded(folderPath: String, excluded: Boolean) {
        if (excluded) {
            excludedFolderDao.exclude(ExcludedFolderEntity(folderPath))
            _excludedSnapshot.value = _excludedSnapshot.value + folderPath
        } else {
            excludedFolderDao.include(folderPath)
            _excludedSnapshot.value = _excludedSnapshot.value - folderPath
        }
    }

    fun getVisibleSongsSnapshot(): List<Song> {
        val durationFiltered = PlaybackLogic.filterByMinDuration(_allSongs.value, _minDurationSec.value)
        return PlaybackLogic.filterVisibleSongs(durationFiltered, _excludedSnapshot.value)
    }

    fun getVisibleFoldersSnapshot(): List<MusicFolder> {
        val durationFiltered = PlaybackLogic.filterByMinDuration(_allSongs.value, _minDurationSec.value)
        return PlaybackLogic.buildFolders(durationFiltered, _excludedSnapshot.value)
            .filterNot { it.isExcluded }
    }

    fun getSongsInFolder(folderPath: String): List<Song> {
        return getVisibleSongsSnapshot().filter { it.folderPath == folderPath }
    }

    fun findSongById(songId: Long): Song? {
        return getVisibleSongsSnapshot().firstOrNull { it.id == songId }
            ?: _allSongs.value.firstOrNull { it.id == songId }
    }

    private fun queryMediaStoreAudio(): List<Song> {
        val result = mutableListOf<Song>()
        val contentResolver = context.contentResolver

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.DURATION} > 0 AND " +
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR " +
            "(${MediaStore.Audio.Media.IS_RINGTONE} == 0 AND " +
            "${MediaStore.Audio.Media.IS_ALARM} == 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} == 0))"

        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        try {
            contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                val albumArtBase = Uri.parse("content://media/external/audio/albumart")

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(displayNameCol).orEmpty().ifBlank { "track_$id" }
                    val rawTitle = cursor.getString(titleCol).orEmpty()
                    val title = rawTitle.ifBlank { displayName.substringBeforeLast('.') }
                    val rawArtist = cursor.getString(artistCol).orEmpty()
                    val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") "Unknown Artist" else rawArtist
                    val rawAlbum = cursor.getString(albumCol).orEmpty()
                    val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") "Unknown Album" else rawAlbum
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol)
                    val dateAdded = cursor.getLong(dateAddedCol)
                    val sizeBytes = cursor.getLong(sizeCol)
                    val mimeType = cursor.getString(mimeCol).orEmpty()
                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol) else null

                    val (folderPath, folderName) = resolveFolder(relativePath, dataPath)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val albumArtUri = if (albumId > 0) {
                        ContentUris.withAppendedId(albumArtBase, albumId)
                    } else {
                        null
                    }

                    result.add(
                        Song(
                            id = id,
                            contentUri = contentUri,
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            albumArtUri = albumArtUri,
                            durationMs = durationMs,
                            folderPath = folderPath,
                            folderName = folderName,
                            displayName = displayName,
                            dateAdded = dateAdded,
                            sizeBytes = sizeBytes,
                            mimeType = mimeType,
                            dataPath = dataPath
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet.
        }

        return result
    }

    private fun resolveFolder(relativePath: String?, dataPath: String?): Pair<String, String> {
        if (!dataPath.isNullOrBlank()) {
            val parent = File(dataPath).parentFile
            if (parent != null) {
                val path = parent.absolutePath
                val name = parent.name.ifBlank { path }
                return path to name
            }
        }
        val cleanRel = relativePath?.trim('/')?.ifBlank { "Internal Storage" } ?: "Music"
        val name = cleanRel.substringAfterLast('/').ifBlank { cleanRel }
        return cleanRel to name
    }
}
