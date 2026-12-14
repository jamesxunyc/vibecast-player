package com.cartune.player.audio

object EqualizerBands {
    const val BAND_COUNT = 10
    const val MIN_GAIN_DB = -12f
    const val MAX_GAIN_DB = 12f
    const val DEFAULT_Q = 1.41421356

    val CENTER_FREQUENCIES = floatArrayOf(
        31f, 62f, 125f, 250f, 500f,
        1000f, 2000f, 4000f, 8000f, 16000f
    )

    val BAND_LABELS = listOf(
        "31", "62", "125", "250", "500",
        "1k", "2k", "4k", "8k", "16k"
    )

    val FLAT_GAINS: List<Float> = List(BAND_COUNT) { 0f }
}
