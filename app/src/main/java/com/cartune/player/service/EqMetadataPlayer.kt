package com.cartune.player.service

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.cartune.player.data.model.EqualizerState

@OptIn(UnstableApi::class)
class EqMetadataPlayer(
    exoPlayer: Player,
    private val eqStateProvider: () -> EqualizerState,
    private val discoArtworkProvider: () -> ByteArray? = { null },
    private val contextProvider: () -> Context? = { null }
) : ForwardingSimpleBasePlayer(exoPlayer) {

    override fun getState(): State {
        val base = super.getState()
        val playlist = base.playlist
        val currentIdx = base.currentMediaItemIndex
        if (playlist.isEmpty() || currentIdx !in playlist.indices) {
            return base
        }

        val eqState = eqStateProvider()
        val ctx = contextProvider()
        val eqLabel = AutoIconResolver.eqBadgeLabel(eqState, ctx)
        val itemData = playlist[currentIdx]
        val baseMeta = itemData.mediaMetadata ?: itemData.mediaItem.mediaMetadata
        val enrichedArtist = AutoIconResolver.formatArtistWithEq(baseMeta.artist, eqState, ctx)

        val enrichedMetaBuilder = baseMeta.buildUpon()
            .setArtist(enrichedArtist)
            .setSubtitle(eqLabel)
        val discoArtwork = discoArtworkProvider()
        if (discoArtwork != null) {
            // Clear cached URI so Android Auto applies the live disco artwork frame & backdrop palette.
            enrichedMetaBuilder
                .setArtworkUri(null)
                .setArtworkData(discoArtwork, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        val enrichedMeta = enrichedMetaBuilder.build()
        val enrichedMediaItem = itemData.mediaItem.buildUpon()
            .setMediaMetadata(enrichedMeta)
            .build()

        val updatedPlaylist = playlist.toMutableList()
        updatedPlaylist[currentIdx] = itemData.buildUpon()
            .setMediaItem(enrichedMediaItem)
            .setMediaMetadata(enrichedMeta)
            .build()

        return base.buildUpon()
            .setPlaylist(updatedPlaylist)
            .build()
    }

    fun refreshEqMetadata() {
        invalidateState()
    }
}
