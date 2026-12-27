package com.cartune.player.data.model

import android.content.Context
import com.cartune.player.R

enum class DiscoStyle(val id: String, val displayName: String) {
    DISCO_BALL("disco_ball", "Disco Ball"),
    AMBIENT_GLOW("ambient_glow", "Ambient Glow"),
    NEON_RINGS("neon_rings", "Neon Rings");

    fun next(): DiscoStyle {
        val values = entries
        return values[(ordinal + 1) % values.size]
    }

    fun localizedName(context: Context?): String {
        if (context == null) return displayName
        return when (this) {
            DISCO_BALL -> context.getString(R.string.disco_style_ball)
            AMBIENT_GLOW -> context.getString(R.string.disco_style_glow)
            NEON_RINGS -> context.getString(R.string.disco_style_rings)
        }
    }

    companion object {
        fun fromId(id: String?): DiscoStyle {
            return entries.firstOrNull { it.id == id } ?: DISCO_BALL
        }
    }
}

enum class DiscoIntensity(val id: String, val displayName: String) {
    AMBIENT("ambient", "Ambient"),
    PARTY("party", "Party");

    fun toggle(): DiscoIntensity {
        return if (this == AMBIENT) PARTY else AMBIENT
    }

    fun localizedName(context: Context?): String {
        if (context == null) return displayName
        return when (this) {
            AMBIENT -> context.getString(R.string.disco_intensity_ambient)
            PARTY -> context.getString(R.string.disco_intensity_party)
        }
    }

    companion object {
        fun fromId(id: String?): DiscoIntensity {
            return entries.firstOrNull { it.id == id } ?: AMBIENT
        }
    }
}

data class DiscoState(
    val enabled: Boolean = false,
    val style: DiscoStyle = DiscoStyle.DISCO_BALL,
    val intensity: DiscoIntensity = DiscoIntensity.AMBIENT
)
