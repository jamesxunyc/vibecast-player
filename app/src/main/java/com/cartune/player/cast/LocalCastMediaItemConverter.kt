package com.cartune.player.cast

import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.cast.MediaItemConverter
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import com.cartune.player.data.repository.LocalMusicRepository
import com.cartune.player.service.MediaBrowseTree
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaMetadata as CastMediaMetadata
import com.google.android.gms.cast.MediaQueueItem
import com.google.android.gms.common.images.WebImage
import org.json.JSONObject

@OptIn(UnstableApi::class)
class LocalCastMediaItemConverter(
    private val localMusicRepository: LocalMusicRepository,
    private val localCastHttpServer: LocalCastHttpServer
) : MediaItemConverter {

    private val fallbackConverter = DefaultMediaItemConverter()

    override fun toMediaQueueItem(mediaItem: MediaItem): MediaQueueItem {
        val songId = MediaBrowseTree.extractSongId(mediaItem)
        val song = songId?.let { localMusicRepository.findSongById(it) }
        val audioUrl = songId?.let { localCastHttpServer.buildAudioUrl(it) }

        if (song == null || audioUrl == null) {
            return fallbackConverter.toMediaQueueItem(mediaItem)
        }

        val castMetadata = CastMediaMetadata(CastMediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
            putString(CastMediaMetadata.KEY_TITLE, song.title)
            putString(CastMediaMetadata.KEY_ARTIST, song.artist)
            putString(CastMediaMetadata.KEY_ALBUM_TITLE, song.album)
            val artUrl = localCastHttpServer.buildAlbumArtUrl(song.albumId)
            if (artUrl != null) {
                addImage(WebImage(Uri.parse(artUrl)))
            }
        }

        val customData = JSONObject().apply {
            put(KEY_SONG_ID, song.id)
            put(KEY_MEDIA_ID, mediaItem.mediaId)
        }

        val contentType = song.mimeType.ifBlank { "audio/mpeg" }
        val mediaInfo = MediaInfo.Builder(audioUrl)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(contentType)
            .setStreamDuration(song.durationMs.coerceAtLeast(MediaInfo.UNKNOWN_DURATION))
            .setMetadata(castMetadata)
            .setCustomData(customData)
            .build()

        return MediaQueueItem.Builder(mediaInfo).build()
    }

    override fun toMediaItem(mediaQueueItem: MediaQueueItem): MediaItem {
        val mediaInfo = mediaQueueItem.media ?: return fallbackConverter.toMediaItem(mediaQueueItem)
        val customData = mediaInfo.customData
        val songId = customData?.optLong(KEY_SONG_ID, -1L)?.takeIf { it > 0L }
        val originalMediaId = customData?.optString(KEY_MEDIA_ID, "")?.takeIf { it.isNotBlank() }

        if (songId != null) {
            val song = localMusicRepository.findSongById(songId)
            if (song != null) {
                return MediaBrowseTree.songToMediaItem(
                    song = song,
                    customMediaId = originalMediaId ?: (MediaBrowseTree.SONG_PREFIX + song.id)
                )
            }

            val castMeta = mediaInfo.metadata
            val extras = Bundle().apply {
                putLong(MediaBrowseTree.EXTRA_SONG_ID, songId)
            }
            return MediaItem.Builder()
                .setMediaId(originalMediaId ?: (MediaBrowseTree.SONG_PREFIX + songId))
                .setUri(mediaInfo.contentId)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(castMeta?.getString(CastMediaMetadata.KEY_TITLE))
                        .setArtist(castMeta?.getString(CastMediaMetadata.KEY_ARTIST))
                        .setAlbumTitle(castMeta?.getString(CastMediaMetadata.KEY_ALBUM_TITLE))
                        .setArtworkUri(castMeta?.images?.firstOrNull()?.url)
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                        .setExtras(extras)
                        .build()
                )
                .build()
        }

        return fallbackConverter.toMediaItem(mediaQueueItem)
    }

    companion object {
        private const val KEY_SONG_ID = "cartune_song_id"
        private const val KEY_MEDIA_ID = "cartune_media_id"
    }
}
