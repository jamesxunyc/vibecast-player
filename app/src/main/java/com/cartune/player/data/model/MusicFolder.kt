package com.cartune.player.data.model

data class MusicFolder(
    val path: String,
    val name: String,
    val songCount: Int,
    val isExcluded: Boolean
)
