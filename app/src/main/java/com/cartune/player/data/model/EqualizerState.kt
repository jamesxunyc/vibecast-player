package com.cartune.player.data.model

import com.cartune.player.audio.EqualizerBands

data class EqualizerState(
    val enabled: Boolean = false,
    val activePresetId: String = "flat",
    val preampDb: Float = 0f,
    val bandGainsDb: List<Float> = EqualizerBands.FLAT_GAINS,
    val presets: List<EqualizerPreset> = emptyList()
) {
    val activePresetName: String
        get() = if (activePresetId == CUSTOM_UNSAVED_ID) {
            "Custom"
        } else {
            presets.firstOrNull { it.id == activePresetId }?.name ?: "Custom"
        }

    companion object {
        const val CUSTOM_UNSAVED_ID = "custom_unsaved"
    }
}
