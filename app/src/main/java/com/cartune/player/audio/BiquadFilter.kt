package com.cartune.player.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Peaking EQ biquad filter (Audio EQ Cookbook) computed in Double precision
 * using Direct Form II Transposed to prevent low-frequency quantization noise.
 */
class BiquadFilter(channelCount: Int = 2) {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    private var z1 = DoubleArray(channelCount.coerceAtLeast(1))
    private var z2 = DoubleArray(channelCount.coerceAtLeast(1))

    fun setChannelCount(channelCount: Int) {
        val count = channelCount.coerceAtLeast(1)
        if (z1.size != count) {
            z1 = DoubleArray(count)
            z2 = DoubleArray(count)
        }
    }

    fun configure(
        sampleRate: Double,
        freqHz: Double,
        gainDb: Double,
        q: Double = EqualizerBands.DEFAULT_Q
    ) {
        if (sampleRate <= 0.0 || abs(gainDb) < 0.05 || freqHz >= sampleRate * 0.49) {
            b0 = 1.0
            b1 = 0.0
            b2 = 0.0
            a1 = 0.0
            a2 = 0.0
            return
        }

        val a = 10.0.pow(gainDb / 40.0)
        val omega0 = 2.0 * PI * freqHz / sampleRate
        val cosOmega = cos(omega0)
        val alpha = sin(omega0) / (2.0 * q)

        val rawB0 = 1.0 + alpha * a
        val rawB1 = -2.0 * cosOmega
        val rawB2 = 1.0 - alpha * a
        val rawA0 = 1.0 + alpha / a
        val rawA1 = -2.0 * cosOmega
        val rawA2 = 1.0 - alpha / a

        b0 = rawB0 / rawA0
        b1 = rawB1 / rawA0
        b2 = rawB2 / rawA0
        a1 = rawA1 / rawA0
        a2 = rawA2 / rawA0
    }

    fun process(sample: Double, channel: Int): Double {
        val out = b0 * sample + z1[channel]
        z1[channel] = b1 * sample - a1 * out + z2[channel]
        z2[channel] = b2 * sample - a2 * out
        return out
    }

    fun reset() {
        z1.fill(0.0)
        z2.fill(0.0)
    }
}
