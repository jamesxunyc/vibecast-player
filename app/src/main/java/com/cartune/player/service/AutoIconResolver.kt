package com.cartune.player.service

import android.content.Context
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

    fun repeatDisplayName(repeatMode: Int, context: Context? = null): String {
        return when (repeatMode) {
            Player.REPEAT_MODE_ALL -> context?.getString(R.string.repeat_all) ?: "Repeat: All"
            Player.REPEAT_MODE_ONE -> context?.getString(R.string.repeat_one) ?: "Repeat: One"
            else -> context?.getString(R.string.repeat_off) ?: "Repeat: Off"
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun shouldShowShuffleButton(repeatMode: Int): Boolean {
        return true
    }

    @Suppress("UNUSED_PARAMETER")
    fun orderedActionIds(repeatMode: Int): List<String> {
        return listOf(
            PlaybackService.ACTION_CYCLE_REPEAT,
            PlaybackService.ACTION_CYCLE_EQ,
            PlaybackService.ACTION_TOGGLE_LIKE,
            PlaybackService.ACTION_TOGGLE_SHUFFLE
        )
    }

    @DrawableRes
    fun shuffleIconRes(shuffleEnabled: Boolean): Int {
        return if (shuffleEnabled) R.drawable.ic_shuffle_on else R.drawable.ic_shuffle_off
    }

    fun shuffleDisplayName(shuffleEnabled: Boolean, context: Context? = null): String {
        return if (shuffleEnabled) {
            context?.getString(R.string.shuffle_on) ?: "Shuffle: On"
        } else {
            context?.getString(R.string.shuffle_off) ?: "Shuffle: Off"
        }
    }

    @DrawableRes
    fun likeIconRes(isLiked: Boolean): Int {
        return if (isLiked) R.drawable.ic_like_on else R.drawable.ic_like_off
    }

    fun likeDisplayName(isLiked: Boolean, context: Context? = null): String {
        return if (isLiked) {
            context?.getString(R.string.liked_favor_list) ?: "Liked (Favor list)"
        } else {
            context?.getString(R.string.like) ?: "Like"
        }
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

    fun eqBadgeLabel(eqState: EqualizerState, context: Context? = null): String {
        return if (eqState.enabled) {
            context?.getString(R.string.eq_badge_on, eqState.activePresetName) ?: "EQ: ${eqState.activePresetName}"
        } else {
            context?.getString(R.string.eq_badge_off) ?: "EQ: Off"
        }
    }

    fun formatArtistWithEq(
        artist: CharSequence?,
        eqState: EqualizerState,
        context: Context? = null
    ): String {
        val baseArtist = artist?.toString()?.takeIf { it.isNotBlank() }
            ?: (context?.getString(R.string.unknown_artist) ?: "Unknown Artist")
        val suffix = eqBadgeLabel(eqState, context)
        return "$baseArtist • $suffix"
    }
}
