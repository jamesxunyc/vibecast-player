package com.cartune.player.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

class AutoArtworkProvider(private val context: Context?) {
    private val cache = ConcurrentHashMap<Int, ByteArray>()

    fun pngBytes(@DrawableRes resId: Int): ByteArray? {
        val ctx = context ?: return null
        return cache.getOrPut(resId) {
            renderDrawableToPng(ctx, resId) ?: ByteArray(0)
        }.takeIf { it.isNotEmpty() }
    }

    private fun renderDrawableToPng(context: Context, @DrawableRes resId: Int): ByteArray? {
        return try {
            val drawable = ContextCompat.getDrawable(context, resId)?.mutate() ?: return null
            val size = 96
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            ByteArrayOutputStream().use { baos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
                baos.toByteArray()
            }.also {
                bitmap.recycle()
            }
        } catch (_: Throwable) {
            null
        }
    }
}
