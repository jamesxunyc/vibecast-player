package com.cartune.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.pow
import kotlin.math.roundToInt

data class EqDspConfig(
    val enabled: Boolean = false,
    val preampDb: Float = 0f,
    val bandGainsDb: List<Float> = EqualizerBands.FLAT_GAINS
)

@OptIn(UnstableApi::class)
class EqualizerAudioProcessor(
    private val beatAnalyzer: AudioBeatAnalyzer? = null
) : BaseAudioProcessor() {

    @Volatile
    private var targetConfig: EqDspConfig = EqDspConfig()

    @Volatile
    private var configVersion: Int = 0

    private var appliedConfig: EqDspConfig = EqDspConfig()
    private var appliedVersion: Int = -1
    private var preampLinear: Double = 1.0

    private val filters = Array(EqualizerBands.BAND_COUNT) { BiquadFilter(2) }
    private var sampleRateHz: Double = 44100.0
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT

    fun updateConfig(enabled: Boolean, preampDb: Float, bandGainsDb: List<Float>) {
        val clampedGains = List(EqualizerBands.BAND_COUNT) { idx ->
            (bandGainsDb.getOrNull(idx) ?: 0f)
                .coerceIn(EqualizerBands.MIN_GAIN_DB, EqualizerBands.MAX_GAIN_DB)
        }
        val clampedPreamp = preampDb.coerceIn(EqualizerBands.MIN_GAIN_DB, EqualizerBands.MAX_GAIN_DB)
        targetConfig = EqDspConfig(
            enabled = enabled,
            preampDb = clampedPreamp,
            bandGainsDb = clampedGains
        )
        configVersion++
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }

        sampleRateHz = inputAudioFormat.sampleRate.toDouble()
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding

        for (filter in filters) {
            filter.setChannelCount(channelCount)
            filter.reset()
        }
        appliedVersion = -1
        syncCoefficientsIfNeeded()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        syncCoefficientsIfNeeded()

        beatAnalyzer?.let { analyzer ->
            when (encoding) {
                C.ENCODING_PCM_16BIT -> analyzer.analyzePcm16(inputBuffer, channelCount, sampleRateHz.toInt())
                C.ENCODING_PCM_FLOAT -> analyzer.analyzePcmFloat(inputBuffer, channelCount, sampleRateHz.toInt())
            }
        }

        val outBuffer = replaceOutputBuffer(remaining)
        if (!appliedConfig.enabled) {
            outBuffer.put(inputBuffer)
            outBuffer.flip()
            return
        }

        when (encoding) {
            C.ENCODING_PCM_16BIT -> processPcm16(inputBuffer, outBuffer)
            C.ENCODING_PCM_FLOAT -> processPcmFloat(inputBuffer, outBuffer)
            else -> outBuffer.put(inputBuffer)
        }
        outBuffer.flip()
    }

    private fun processPcm16(inputBuffer: ByteBuffer, outBuffer: ByteBuffer) {
        val frameBytes = channelCount * 2
        val frameCount = inputBuffer.remaining() / frameBytes
        val gain = preampLinear

        for (frame in 0 until frameCount) {
            for (ch in 0 until channelCount) {
                val lo = inputBuffer.get().toInt() and 0xFF
                val hi = inputBuffer.get().toInt()
                val rawSample = (hi shl 8) or lo

                var sample = (rawSample / 32768.0) * gain
                for (b in filters.indices) {
                    sample = filters[b].process(sample, ch)
                }
                val outSample = (sample.coerceIn(-1.0, 1.0) * 32767.0)
                    .roundToInt()
                    .coerceIn(-32768, 32767)

                outBuffer.put((outSample and 0xFF).toByte())
                outBuffer.put(((outSample shr 8) and 0xFF).toByte())
            }
        }
    }

    private fun processPcmFloat(inputBuffer: ByteBuffer, outBuffer: ByteBuffer) {
        val frameBytes = channelCount * 4
        val frameCount = inputBuffer.remaining() / frameBytes
        val gain = preampLinear

        for (frame in 0 until frameCount) {
            for (ch in 0 until channelCount) {
                var sample = inputBuffer.float.toDouble() * gain
                for (b in filters.indices) {
                    sample = filters[b].process(sample, ch)
                }
                outBuffer.putFloat(sample.coerceIn(-1.0, 1.0).toFloat())
            }
        }
    }

    private fun syncCoefficientsIfNeeded() {
        val version = configVersion
        if (version == appliedVersion) return

        val config = targetConfig
        appliedConfig = config
        appliedVersion = version
        preampLinear = 10.0.pow(config.preampDb / 20.0)

        for (i in filters.indices) {
            val freq = EqualizerBands.CENTER_FREQUENCIES[i].toDouble()
            val bandGain = config.bandGainsDb.getOrElse(i) { 0f }.toDouble()
            filters[i].configure(sampleRateHz, freq, bandGain, EqualizerBands.DEFAULT_Q)
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onFlush() {
        beatAnalyzer?.reset()
        for (filter in filters) {
            filter.reset()
        }
    }

    override fun onReset() {
        beatAnalyzer?.reset()
        for (filter in filters) {
            filter.reset()
        }
        appliedVersion = -1
    }
}
