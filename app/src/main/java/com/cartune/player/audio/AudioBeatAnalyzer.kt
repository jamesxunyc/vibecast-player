package com.cartune.player.audio

import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class AudioEnergySnapshot(
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val overall: Float = 0f,
    val beatPulse: Float = 0f,
    val timestampMs: Long = 0L
)

/**
 * Lightweight, zero-allocation audio energy and beat analyzer tapped from ExoPlayer's PCM stream.
 * All public reads return an immutable [AudioEnergySnapshot] safely across threads.
 */
class AudioBeatAnalyzer(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    @Volatile
    private var latestSnapshot = AudioEnergySnapshot()

    private var lowState = 0.0
    private var highPrevIn = 0.0
    private var highState = 0.0

    private var smoothBass = 0f
    private var smoothMid = 0f
    private var smoothTreble = 0f
    private var avgBass = 0f
    private var beatPulse = 0f
    private var lastBeatMs = 0L

    fun snapshot(): AudioEnergySnapshot = latestSnapshot

    fun reset() {
        lowState = 0.0
        highPrevIn = 0.0
        highState = 0.0
        smoothBass = 0f
        smoothMid = 0f
        smoothTreble = 0f
        avgBass = 0f
        beatPulse = 0f
        lastBeatMs = 0L
        latestSnapshot = AudioEnergySnapshot()
    }

    /**
     * Reads signed 16-bit little-endian PCM from [buffer] without mutating its position or limit.
     */
    fun analyzePcm16(buffer: ByteBuffer, channelCount: Int, sampleRateHz: Int) {
        if (channelCount <= 0 || sampleRateHz <= 0) return
        val start = buffer.position()
        val limit = buffer.limit()
        val frameBytes = channelCount * 2
        val frameCount = (limit - start) / frameBytes
        if (frameCount <= 0) return

        val lowAlpha = lowPassAlpha(240.0, sampleRateHz)
        val highAlpha = highPassAlpha(2400.0, sampleRateHz)

        var bassSq = 0.0
        var midSq = 0.0
        var trebleSq = 0.0
        var pos = start

        for (frame in 0 until frameCount) {
            var mono = 0.0
            for (ch in 0 until channelCount) {
                val lo = buffer.get(pos).toInt() and 0xFF
                val hi = buffer.get(pos + 1).toInt()
                val raw = (hi shl 8) or lo
                mono += raw / 32768.0
                pos += 2
            }
            mono /= channelCount

            lowState += lowAlpha * (mono - lowState)
            val lowSample = lowState
            highState = highAlpha * (highState + mono - highPrevIn)
            highPrevIn = mono
            val highSample = highState
            val midSample = mono - lowSample - highSample

            bassSq += lowSample * lowSample
            midSq += midSample * midSample
            trebleSq += highSample * highSample
        }

        publishBands(
            rawBass = sqrt(bassSq / frameCount).toFloat(),
            rawMid = sqrt(midSq / frameCount).toFloat(),
            rawTreble = sqrt(trebleSq / frameCount).toFloat()
        )
    }

    /**
     * Reads 32-bit float PCM from [buffer] without mutating its position or limit.
     */
    fun analyzePcmFloat(buffer: ByteBuffer, channelCount: Int, sampleRateHz: Int) {
        if (channelCount <= 0 || sampleRateHz <= 0) return
        val start = buffer.position()
        val limit = buffer.limit()
        val frameBytes = channelCount * 4
        val frameCount = (limit - start) / frameBytes
        if (frameCount <= 0) return

        val lowAlpha = lowPassAlpha(240.0, sampleRateHz)
        val highAlpha = highPassAlpha(2400.0, sampleRateHz)

        var bassSq = 0.0
        var midSq = 0.0
        var trebleSq = 0.0
        var pos = start

        for (frame in 0 until frameCount) {
            var mono = 0.0
            for (ch in 0 until channelCount) {
                mono += buffer.getFloat(pos).toDouble().coerceIn(-1.0, 1.0)
                pos += 4
            }
            mono /= channelCount

            lowState += lowAlpha * (mono - lowState)
            val lowSample = lowState
            highState = highAlpha * (highState + mono - highPrevIn)
            highPrevIn = mono
            val highSample = highState
            val midSample = mono - lowSample - highSample

            bassSq += lowSample * lowSample
            midSq += midSample * midSample
            trebleSq += highSample * highSample
        }

        publishBands(
            rawBass = sqrt(bassSq / frameCount).toFloat(),
            rawMid = sqrt(midSq / frameCount).toFloat(),
            rawTreble = sqrt(trebleSq / frameCount).toFloat()
        )
    }

    private fun publishBands(rawBass: Float, rawMid: Float, rawTreble: Float) {
        // Empirical scaling maps typical music RMS (~0.02..0.45) cleanly into 0..1 visual range.
        val scaledBass = (rawBass * 2.6f).coerceIn(0f, 1f)
        val scaledMid = (rawMid * 2.8f).coerceIn(0f, 1f)
        val scaledTreble = (rawTreble * 3.4f).coerceIn(0f, 1f)

        smoothBass = smoothEnvelope(smoothBass, scaledBass, attack = 0.55f, release = 0.16f)
        smoothMid = smoothEnvelope(smoothMid, scaledMid, attack = 0.45f, release = 0.18f)
        smoothTreble = smoothEnvelope(smoothTreble, scaledTreble, attack = 0.45f, release = 0.20f)

        avgBass = avgBass * 0.90f + scaledBass * 0.10f
        val now = clockMs()
        val isBeatSpike = scaledBass > max(avgBass * 1.32f, 0.12f) && (now - lastBeatMs >= 160L)
        if (isBeatSpike) {
            beatPulse = 1f
            lastBeatMs = now
        } else {
            beatPulse = (beatPulse * 0.84f).coerceAtLeast(0f)
        }

        val overall = (smoothBass * 0.5f + smoothMid * 0.3f + smoothTreble * 0.2f).coerceIn(0f, 1f)
        latestSnapshot = AudioEnergySnapshot(
            bass = smoothBass,
            mid = smoothMid,
            treble = smoothTreble,
            overall = overall,
            beatPulse = beatPulse,
            timestampMs = now
        )
    }

    private fun smoothEnvelope(prev: Float, target: Float, attack: Float, release: Float): Float {
        val coeff = if (target > prev) attack else release
        return (prev + (target - prev) * coeff).coerceIn(0f, 1f)
    }

    private fun lowPassAlpha(cutoffHz: Double, sampleRateHz: Int): Double {
        val rc = 1.0 / (2.0 * PI * cutoffHz)
        val dt = 1.0 / sampleRateHz
        return (dt / (rc + dt)).coerceIn(0.001, 0.999)
    }

    private fun highPassAlpha(cutoffHz: Double, sampleRateHz: Int): Double {
        val rc = 1.0 / (2.0 * PI * cutoffHz)
        val dt = 1.0 / sampleRateHz
        return (rc / (rc + dt)).coerceIn(0.001, 0.999)
    }

    companion object {
        /**
         * Smooth synthetic energy generator used when audio streams remotely (e.g. Chromecast).
         */
        fun syntheticSnapshot(nowMs: Long, isParty: Boolean): AudioEnergySnapshot {
            val sec = nowMs / 1000.0
            val bpmHz = if (isParty) 2.15 else 1.85
            val phase = sec * bpmHz * 2.0 * PI
            val bass = (0.48 + 0.36 * sin(phase)).toFloat().coerceIn(0f, 1f)
            val mid = (0.42 + 0.30 * sin(phase * 0.7 + 1.1)).toFloat().coerceIn(0f, 1f)
            val treble = (0.35 + 0.28 * cos(phase * 1.3 + 0.4)).toFloat().coerceIn(0f, 1f)
            val beatRaw = ((sin(phase) + 1.0) * 0.5)
            val beatPulse = (beatRaw * beatRaw * if (isParty) 0.95 else 0.65).toFloat().coerceIn(0f, 1f)
            val overall = (bass * 0.5f + mid * 0.3f + treble * 0.2f).coerceIn(0f, 1f)
            return AudioEnergySnapshot(
                bass = bass,
                mid = mid,
                treble = treble,
                overall = overall,
                beatPulse = beatPulse,
                timestampMs = nowMs
            )
        }
    }
}
