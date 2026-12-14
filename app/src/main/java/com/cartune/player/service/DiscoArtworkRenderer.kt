package com.cartune.player.service

import android.graphics.Bitmap
import android.graphics.Canvas
import com.cartune.player.audio.AudioEnergySnapshot
import com.cartune.player.data.model.DiscoState
import com.cartune.player.disco.DiscoCanvasDrawer
import java.io.ByteArrayOutputStream

/**
 * Generates compact JPEG artwork frames for Android Auto's media template
 * so album art and blurred backdrop colors pulse smoothly with the music.
 */
class DiscoArtworkRenderer(
    private val sizePx: Int = 320
) {
    private val drawer = DiscoCanvasDrawer()
    private var bitmap: Bitmap? = null
    private var canvas: Canvas? = null
    private val outStream = ByteArrayOutputStream(24 * 1024)

    @Synchronized
    fun renderFrameBytes(
        timeSec: Float,
        energy: AudioEnergySnapshot,
        state: DiscoState
    ): ByteArray {
        val bmp = bitmap?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(
            sizePx,
            sizePx,
            Bitmap.Config.ARGB_8888
        ).also {
            bitmap = it
            canvas = Canvas(it)
        }
        val drawCanvas = canvas ?: Canvas(bmp).also { canvas = it }
        drawer.drawFrame(
            canvas = drawCanvas,
            width = sizePx,
            height = sizePx,
            timeSec = timeSec,
            energy = energy,
            state = state,
            isPlaying = true
        )
        outStream.reset()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, outStream)
        return outStream.toByteArray()
    }

    @Synchronized
    fun release() {
        canvas = null
        bitmap?.recycle()
        bitmap = null
    }
}
