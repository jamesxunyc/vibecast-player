package com.cartune.player.data.model

data class EqualizerPreset(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val preampDb: Float,
    val bandGainsDb: List<Float>
)
