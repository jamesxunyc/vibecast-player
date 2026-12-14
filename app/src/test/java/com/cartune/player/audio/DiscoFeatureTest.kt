package com.cartune.player.audio

import androidx.media3.common.Player
import com.cartune.player.data.model.DiscoIntensity
import com.cartune.player.data.model.DiscoState
import com.cartune.player.data.model.DiscoStyle
import com.cartune.player.data.model.EqualizerState
import com.cartune.player.data.repository.BuiltInEqPresets
import com.cartune.player.service.AutoIconResolver
import com.cartune.player.service.MediaBrowseTree
import com.cartune.player.service.PlaybackService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class DiscoFeatureTest {

    @Test
    fun beatAnalyzerProducesZeroOnSilenceAndPreservesBufferBounds() {
        var fakeTime = 1_000L
        val analyzer = AudioBeatAnalyzer { fakeTime }
        val buffer = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
        buffer.position(64)
        buffer.limit(2048)

        analyzer.analyzePcm16(buffer, channelCount = 2, sampleRateHz = 44100)

        assertEquals(64, buffer.position())
        assertEquals(2048, buffer.limit())
        val snap = analyzer.snapshot()
        assertEquals(0f, snap.bass, 0.0001f)
        assertEquals(0f, snap.mid, 0.0001f)
        assertEquals(0f, snap.treble, 0.0001f)
        assertEquals(0f, snap.beatPulse, 0.0001f)
    }

    @Test
    fun beatAnalyzerDetectsLowBassPulseWithoutMutatingBuffer() {
        var fakeTime = 1_000L
        val analyzer = AudioBeatAnalyzer { fakeTime }

        // Quiet warm-up chunk
        val quietBuf = createSinePcm16(freqHz = 80.0, amplitude = 0.03, frames = 1024, sampleRateHz = 44100)
        analyzer.analyzePcm16(quietBuf, channelCount = 2, sampleRateHz = 44100)

        fakeTime += 250L
        val loudBassBuf = createSinePcm16(freqHz = 75.0, amplitude = 0.85, frames = 2048, sampleRateHz = 44100)
        val beforePos = loudBassBuf.position()
        val beforeLimit = loudBassBuf.limit()
        analyzer.analyzePcm16(loudBassBuf, channelCount = 2, sampleRateHz = 44100)

        assertEquals(beforePos, loudBassBuf.position())
        assertEquals(beforeLimit, loudBassBuf.limit())

        val snap = analyzer.snapshot()
        assertTrue("Expected dominant bass energy, got bass=${snap.bass} treble=${snap.treble}", snap.bass > snap.treble)
        assertTrue("Expected beat impulse after quiet-to-loud bass jump", snap.beatPulse > 0.5f)
        assertTrue("Expected non-zero overall energy", snap.overall > 0.1f)
    }

    @Test
    fun syntheticSnapshotRemainsNormalized() {
        listOf(false, true).forEach { isParty ->
            for (t in 0L..5_000L step 250L) {
                val snap = AudioBeatAnalyzer.syntheticSnapshot(t, isParty = isParty)
                assertTrue(snap.bass in 0f..1f)
                assertTrue(snap.mid in 0f..1f)
                assertTrue(snap.treble in 0f..1f)
                assertTrue(snap.overall in 0f..1f)
                assertTrue(snap.beatPulse in 0f..1f)
            }
        }
    }

    @Test
    fun discoEnumsCycleCleanly() {
        assertEquals(DiscoStyle.AMBIENT_GLOW, DiscoStyle.DISCO_BALL.next())
        assertEquals(DiscoStyle.NEON_RINGS, DiscoStyle.AMBIENT_GLOW.next())
        assertEquals(DiscoStyle.DISCO_BALL, DiscoStyle.NEON_RINGS.next())
        assertEquals(DiscoStyle.DISCO_BALL, DiscoStyle.fromId("unknown"))

        assertEquals(DiscoIntensity.PARTY, DiscoIntensity.AMBIENT.toggle())
        assertEquals(DiscoIntensity.AMBIENT, DiscoIntensity.PARTY.toggle())
        assertEquals(DiscoIntensity.AMBIENT, DiscoIntensity.fromId("unknown"))
    }

    @Test
    fun mediaBrowseTreeExposesDiscoControlsAndKeepsCompactButtonsIntact() {
        val eqState = EqualizerState(enabled = true, activePresetId = "jazz", presets = BuiltInEqPresets.ALL)
        val discoState = DiscoState(
            enabled = true,
            style = DiscoStyle.NEON_RINGS,
            intensity = DiscoIntensity.PARTY
        )
        val items = MediaBrowseTree.equalizerItems(eqState, discoState)

        val ids = items.map { it.mediaId }
        assertTrue(MediaBrowseTree.DISCO_TOGGLE_ID in ids)
        assertTrue(MediaBrowseTree.DISCO_STYLE_CYCLE_ID in ids)
        assertTrue(MediaBrowseTree.DISCO_INTENSITY_TOGGLE_ID in ids)
        assertTrue(MediaBrowseTree.EQ_TOGGLE_ID in ids)

        val toggleItem = items.first { it.mediaId == MediaBrowseTree.DISCO_TOGGLE_ID }
        assertEquals("Disco Effects: On", toggleItem.mediaMetadata.title.toString())

        val styleItem = items.first { it.mediaId == MediaBrowseTree.DISCO_STYLE_CYCLE_ID }
        assertEquals("Disco Style: Neon Rings", styleItem.mediaMetadata.title.toString())

        val intensityItem = items.first { it.mediaId == MediaBrowseTree.DISCO_INTENSITY_TOGGLE_ID }
        assertEquals("Disco Intensity: Party", intensityItem.mediaMetadata.title.toString())

        // Compact 3-button right-side AA card order must stay untouched.
        val compactTop3 = AutoIconResolver.orderedActionIds(Player.REPEAT_MODE_ALL).take(3)
        assertEquals(
            listOf(
                PlaybackService.ACTION_CYCLE_REPEAT,
                PlaybackService.ACTION_CYCLE_EQ,
                PlaybackService.ACTION_TOGGLE_LIKE
            ),
            compactTop3
        )
        assertFalse(compactTop3.contains(PlaybackService.ACTION_TOGGLE_SHUFFLE))
    }

    private fun createSinePcm16(
        freqHz: Double,
        amplitude: Double,
        frames: Int,
        sampleRateHz: Int
    ): ByteBuffer {
        val buf = ByteBuffer.allocate(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val sample = (sin(2.0 * PI * freqHz * i / sampleRateHz) * amplitude * 32767.0)
                .roundToInt()
                .coerceIn(-32768, 32767)
                .toShort()
            buf.putShort(sample)
            buf.putShort(sample)
        }
        buf.flip()
        return buf
    }
}
