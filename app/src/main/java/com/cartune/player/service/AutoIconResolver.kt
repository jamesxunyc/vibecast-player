package com.cartune.player.service

import androidx.annotation.DrawableRes
import androidx.media3.common.Player
import com.cartune.player.R
import com.cartune.player.data.model.EqualizerState

object AutoIconResolver {

    @DrawableRes
    fun repeatIconRes(repeatMode: Int): Int {
        return when (repeatMode) {
            Player.REPEAT_MODE_ALL -> R.drawable.ic_repeat_all
            Player.REPEAT_MODE_ONE -> R.drawable.ic_repeat_one
            else -> R.drawable.ic_repeat_off
        }
    }

    fun repeatDisplayName(repeatMode: Int): String {
        return when (repeatMode) {
            Player.REPEAT_MODE_ALL -> "Repeat: All"
            Player.REPEAT_MODE_ONE -> "Repeat: One"
            else -> "Repeat: Off"
        }
    }

    fun shouldShowShuffleButton(repeatMode: Int): Boolean {
        return repeatMode == Player.REPEAT_MODE_ALL
    }

    fun orderedActionIds(repeatMode: Int): List<String> {
        return buildList {
            if (shouldShowShuffleButton(repeatMode)) {
                add(PlaybackService.ACTION_TOGGLE_SHUFFLE)
            }
            add(PlaybackService.ACTION_CYCLE_REPEAT)
            add(PlaybackService.ACTION_CYCLE_EQ)
            add(PlaybackService.ACTION_TOGGLE_LIKE)
        }
    }

    @DrawableRes
    fun shuffleIconRes(shuffleEnabled: Boolean): Int {
        return if (shuffleEnabled) R.drawable.ic_shuffle_on else R.drawable.ic_shuffle_off
    }

    fun shuffleDisplayName(shuffleEnabled: Boolean): String {
        return if (shuffleEnabled) "Shuffle: On" else "Shuffle: Off"
    }

    @DrawableRes
    fun likeIconRes(isLiked: Boolean): Int {
        return if (isLiked) R.drawable.ic_like_on else R.drawable.ic_like_off
    }

    fun likeDisplayName(isLiked: Boolean): String {
        return if (isLiked) "Liked (Favor list)" else "Like"
    }

    @DrawableRes
    fun eqIconRes(enabled: Boolean, activePresetId: String): Int {
        if (!enabled) return R.drawable.ic_eq_off
        return when (activePresetId) {
            "flat" -> R.drawable.ic_eq_flat
            "bass_boost" -> R.drawable.ic_eq_bass
            "rock" -> R.drawable.ic_eq_rock
            "pop" -> R.drawable.ic_eq_pop
            "jazz" -> R.drawable.ic_eq_jazz
            "classical" -> R.drawable.ic_eq_classical
            "vocal" -> R.drawable.ic_eq_vocal
            else -> R.drawable.ic_eq_custom
        }
    }

    fun eqBadgeLabel(eqState: EqualizerState): String {
        return if (eqState.enabled) {
            "EQ: ${eqState.activePresetName}"
        } else {
            "EQ: Off"
        }
    }

    fun formatArtistWithEq(artist: CharSequence?, eqState: EqualizerState): String {
        val baseArtist = artist?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
        val suffix = eqBadgeLabel(eqState)
        return "$baseArtist • $suffix"
    }
}
