package com.cartune.player.data.model

import android.net.Uri

interface FolderScopedItem {
    val folderPath: String
    val folderName: String
}

data class Song(
    val id: Long,
    val contentUri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtUri: Uri?,
    val durationMs: Long,
    override val folderPath: String,
    override val folderName: String,
    val displayName: String,
    val dateAdded: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val dataPath: String? = null
) : FolderScopedItem
