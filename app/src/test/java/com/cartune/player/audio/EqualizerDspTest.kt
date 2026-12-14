package com.cartune.player.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class EqualizerDspTest {

    private fun generateSineSamples(
        freqHz: Double,
        sampleRate: Double,
        count: Int,
        amplitude: Double = 0.2
    ): DoubleArray {
        return DoubleArray(count) { i ->
            amplitude * sin(2.0 * PI * freqHz * i / sampleRate)
        }
    }

    private fun rms(samples: DoubleArray, skipInitial: Int = 512): Double {
        var sumSq = 0.0
        var n = 0
        for (i in skipInitial until samples.size) {
            sumSq += samples[i] * samples[i]
            n++
        }
        return sqrt(sumSq / n.coerceAtLeast(1))
    }

    @Test
    fun biquadBoostsTargetFrequencyAndLeavesFarBandNearUnity() {
        val sampleRate = 48000.0
        val filter = BiquadFilter(channelCount = 1)
        filter.configure(sampleRate = sampleRate, freqHz = 62.0, gainDb = 12.0)

        val lowInput = generateSineSamples(freqHz = 62.0, sampleRate = sampleRate, count = 8192)
        val lowOutput = DoubleArray(lowInput.size) { i -> filter.process(lowInput[i], 0) }
        val lowRatio = rms(lowOutput) / rms(lowInput)
        assertTrue("Expected >3.0x RMS boost at 62 Hz, got $lowRatio", lowRatio > 3.0)

        filter.reset()
        val highInput = generateSineSamples(freqHz = 4000.0, sampleRate = sampleRate, count = 8192)
        val highOutput = DoubleArray(highInput.size) { i -> filter.process(highInput[i], 0) }
        val highRatio = rms(highOutput) / rms(highInput)
        assertTrue("Expected 4000 Hz near unity (0.85..1.15), got $highRatio", highRatio in 0.85..1.15)
    }

    @Suppress("DEPRECATION")
    @Test
    fun processorPassesThroughWhenDisabledAndBoostsWhenEnabled() {
        val processor = EqualizerAudioProcessor()
        val format = AudioProcessor.AudioFormat(44100, 1, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()

        val sine = generateSineSamples(freqHz = 1000.0, sampleRate = 44100.0, count = 4096, amplitude = 0.15)
        val inputBytes = ByteArray(sine.size * 2)
        val inBufForFill = ByteBuffer.wrap(inputBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in sine) {
            inBufForFill.putShort((s * 32767.0).roundToInt().toShort())
        }

        // Disabled -> exact byte passthrough
        processor.updateConfig(enabled = false, preampDb = 0f, bandGainsDb = EqualizerBands.FLAT_GAINS)
        val disabledInput = ByteBuffer.wrap(inputBytes).order(ByteOrder.LITTLE_ENDIAN)
        processor.queueInput(disabledInput)
        val disabledOut = processor.output
        val disabledOutBytes = ByteArray(disabledOut.remaining())
        disabledOut.get(disabledOutBytes)
        assertArrayEquals(inputBytes, disabledOutBytes)

        // Enabled with +12 dB at band 5 (1000 Hz)
        val gains = MutableList(EqualizerBands.BAND_COUNT) { 0f }
        gains[5] = 12f
        processor.updateConfig(enabled = true, preampDb = 0f, bandGainsDb = gains)
        processor.flush()

        val enabledInput = ByteBuffer.wrap(inputBytes).order(ByteOrder.LITTLE_ENDIAN)
        processor.queueInput(enabledInput)
        val enabledOut = processor.output.order(ByteOrder.LITTLE_ENDIAN)
        val outDoubles = DoubleArray(sine.size) {
            enabledOut.short.toDouble() / 32768.0
        }
        val gainRatio = rms(outDoubles) / rms(sine)
        assertTrue("Expected >3.0x boost at 1000 Hz when EQ enabled, got $gainRatio", gainRatio > 3.0)
    }
}
