package com.cartune.player.service

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.cartune.player.data.model.EqualizerState

@OptIn(UnstableApi::class)
class EqMetadataPlayer(
    exoPlayer: Player,
    private val eqStateProvider: () -> EqualizerState
) : ForwardingSimpleBasePlayer(exoPlayer) {

    override fun getState(): State {
        val base = super.getState()
        val playlist = base.playlist
        val currentIdx = base.currentMediaItemIndex
        if (playlist.isEmpty() || currentIdx !in playlist.indices) {
            return base
        }

        val eqState = eqStateProvider()
        val eqLabel = AutoIconResolver.eqBadgeLabel(eqState)
        val itemData = playlist[currentIdx]
        val baseMeta = itemData.mediaMetadata ?: itemData.mediaItem.mediaMetadata
        val enrichedArtist = AutoIconResolver.formatArtistWithEq(baseMeta.artist, eqState)

        val enrichedMeta = baseMeta.buildUpon()
            .setArtist(enrichedArtist)
            .setSubtitle(eqLabel)
            .build()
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
