package com.cartune.player.data.model

enum class DiscoStyle(val id: String, val displayName: String) {
    DISCO_BALL("disco_ball", "Disco Ball"),
    AMBIENT_GLOW("ambient_glow", "Ambient Glow"),
    NEON_RINGS("neon_rings", "Neon Rings");

    fun next(): DiscoStyle {
        val values = entries
        return values[(ordinal + 1) % values.size]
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
