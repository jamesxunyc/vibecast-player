package com.cartune.player.data.repository

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.os.Build
import android.provider.MediaStore
import com.cartune.player.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed class PendingFileAction {
    data class Delete(val songs: List<Song>) : PendingFileAction()
    data class Rename(val song: Song, val newBaseName: String) : PendingFileAction()
}

sealed class FileOpResult {
    data object Success : FileOpResult()
    data class NeedsUserConsent(
        val intentSender: IntentSender,
        val pendingAction: PendingFileAction
    ) : FileOpResult()
    data class Error(val message: String) : FileOpResult()
}

class FileOperationsManager(
    private val context: Context,
    private val localMusicRepository: LocalMusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val favoriteRepository: FavoriteRepository
) {
    suspend fun requestDelete(songs: List<Song>): FileOpResult = withContext(Dispatchers.IO) {
        if (songs.isEmpty()) return@withContext FileOpResult.Success

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pendingIntent = MediaStore.createDeleteRequest(
                context.contentResolver,
                songs.map { it.contentUri }
            )
            return@withContext FileOpResult.NeedsUserConsent(
                intentSender = pendingIntent.intentSender,
                pendingAction = PendingFileAction.Delete(songs)
            )
        }

        deleteLegacyOrQ(songs)
    }

    suspend fun completeDeleteAfterConsent(songs: List<Song>): FileOpResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // System MediaStore.createDeleteRequest already deleted the files upon approval.
            val ids = songs.map { it.id }
            playlistRepository.removeSongsEverywhere(ids)
            favoriteRepository.removeSongs(ids)
            localMusicRepository.refreshSuspend()
            FileOpResult.Success
        } else {
            deleteLegacyOrQ(songs)
        }
    }

    private suspend fun deleteLegacyOrQ(songs: List<Song>): FileOpResult {
        val deletedIds = mutableListOf<Long>()
        for ((index, song) in songs.withIndex()) {
            try {
                val rows = context.contentResolver.delete(song.contentUri, null, null)
                if (rows > 0) {
                    deletedIds.add(song.id)
                }
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    if (deletedIds.isNotEmpty()) {
                        playlistRepository.removeSongsEverywhere(deletedIds)
                        favoriteRepository.removeSongs(deletedIds)
                        localMusicRepository.refreshSuspend()
                    }
                    return FileOpResult.NeedsUserConsent(
                        intentSender = e.userAction.actionIntent.intentSender,
                        pendingAction = PendingFileAction.Delete(songs.drop(index))
                    )
                }
                return FileOpResult.Error(e.message ?: "Storage permission required to delete files.")
            } catch (e: Exception) {
                return FileOpResult.Error(e.message ?: "Failed to delete ${song.displayName}")
            }
        }
        if (deletedIds.isNotEmpty()) {
            playlistRepository.removeSongsEverywhere(deletedIds)
            favoriteRepository.removeSongs(deletedIds)
        }
        localMusicRepository.refreshSuspend()
        return FileOpResult.Success
    }

    suspend fun requestRename(song: Song, newBaseName: String): FileOpResult = withContext(Dispatchers.IO) {
        val sanitized = PlaybackLogic.sanitizeFileName(newBaseName, song.displayName)
            ?: return@withContext FileOpResult.Error("Invalid file name.")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pendingIntent = MediaStore.createWriteRequest(
                context.contentResolver,
                listOf(song.contentUri)
            )
            return@withContext FileOpResult.NeedsUserConsent(
                intentSender = pendingIntent.intentSender,
                pendingAction = PendingFileAction.Rename(song, sanitized.first)
            )
        }

        performRename(song, sanitized.first, sanitized.second, allowRecoverablePrompt = true)
    }

    suspend fun completeRenameAfterConsent(song: Song, newBaseName: String): FileOpResult = withContext(Dispatchers.IO) {
        val sanitized = PlaybackLogic.sanitizeFileName(newBaseName, song.displayName)
            ?: return@withContext FileOpResult.Error("Invalid file name.")
        performRename(song, sanitized.first, sanitized.second, allowRecoverablePrompt = false)
    }

    private suspend fun performRename(
        song: Song,
        cleanTitle: String,
        newDisplayName: String,
        allowRecoverablePrompt: Boolean
    ): FileOpResult {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, newDisplayName)
                    put(MediaStore.Audio.Media.TITLE, cleanTitle)
                }
                val updated = context.contentResolver.update(song.contentUri, values, null, null)
                if (updated <= 0) {
                    return FileOpResult.Error("Could not rename ${song.displayName}.")
                }
            } else {
                val oldPath = song.dataPath
                if (!oldPath.isNullOrBlank()) {
                    val oldFile = File(oldPath)
                    val parent = oldFile.parentFile
                    if (oldFile.exists() && parent != null) {
                        val targetFile = File(parent, newDisplayName)
                        if (targetFile.exists() && targetFile.absolutePath != oldFile.absolutePath) {
                            return FileOpResult.Error("A file named $newDisplayName already exists.")
                        }
                        if (!oldFile.renameTo(targetFile)) {
                            return FileOpResult.Error("Permission denied or unable to rename file.")
                        }
                        val values = ContentValues().apply {
                            @Suppress("DEPRECATION")
                            put(MediaStore.Audio.Media.DATA, targetFile.absolutePath)
                            put(MediaStore.Audio.Media.DISPLAY_NAME, newDisplayName)
                            put(MediaStore.Audio.Media.TITLE, cleanTitle)
                        }
                        context.contentResolver.update(song.contentUri, values, null, null)
                        MediaScannerConnection.scanFile(
                            context,
                            arrayOf(targetFile.absolutePath),
                            null,
                            null
                        )
                    } else {
                        val values = ContentValues().apply {
                            put(MediaStore.Audio.Media.DISPLAY_NAME, newDisplayName)
                            put(MediaStore.Audio.Media.TITLE, cleanTitle)
                        }
                        context.contentResolver.update(song.contentUri, values, null, null)
                    }
                }
            }
            localMusicRepository.refreshSuspend()
            return FileOpResult.Success
        } catch (e: SecurityException) {
            if (allowRecoverablePrompt &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                e is RecoverableSecurityException
            ) {
                return FileOpResult.NeedsUserConsent(
                    intentSender = e.userAction.actionIntent.intentSender,
                    pendingAction = PendingFileAction.Rename(song, cleanTitle)
                )
            }
            return FileOpResult.Error(e.message ?: "Storage permission required to rename file.")
        } catch (e: Exception) {
            return FileOpResult.Error(e.message ?: "Failed to rename file.")
        }
    }
}
