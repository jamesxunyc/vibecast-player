package com.cartune.player.disco

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import com.cartune.player.audio.AudioEnergySnapshot
import com.cartune.player.data.model.DiscoIntensity
import com.cartune.player.data.model.DiscoState
import com.cartune.player.data.model.DiscoStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Reusable hardware-friendly Canvas renderer shared across the Phone visualizer,
 * Android Auto dynamic artwork frames, and the full-screen Car App Surface.
 */
class DiscoCanvasDrawer {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val beamPath = Path()
    private val hsvScratch = floatArrayOf(0f, 0.85f, 1f)

    fun drawFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        timeSec: Float,
        energy: AudioEnergySnapshot,
        state: DiscoState,
        isPlaying: Boolean,
        focusRect: Rect? = null
    ) {
        if (width <= 0 || height <= 0) return

        val fx = focusRect?.takeIf { !it.isEmpty }
        val focusCx = fx?.exactCenterX() ?: (width * 0.5f)
        val focusCy = fx?.exactCenterY() ?: (height * 0.5f)
        val focusW = fx?.width()?.toFloat() ?: width.toFloat()
        val focusH = fx?.height()?.toFloat() ?: height.toFloat()
        val focusMin = min(focusW, focusH)

        if (!state.enabled || !isPlaying) {
            drawPausedBackdrop(canvas, width, height, focusCx, focusCy, focusMin, state)
            return
        }

        val speedScale = if (state.intensity == DiscoIntensity.PARTY) 1.25f else 0.55f
        val pulseScale = if (state.intensity == DiscoIntensity.PARTY) 1.0f else 0.55f
        val t = timeSec * speedScale
        val e = AudioEnergySnapshot(
            bass = (energy.bass * pulseScale).coerceIn(0f, 1f),
            mid = (energy.mid * pulseScale).coerceIn(0f, 1f),
            treble = (energy.treble * pulseScale).coerceIn(0f, 1f),
            overall = (energy.overall * pulseScale).coerceIn(0f, 1f),
            beatPulse = (energy.beatPulse * pulseScale).coerceIn(0f, 1f),
            timestampMs = energy.timestampMs
        )

        when (state.style) {
            DiscoStyle.DISCO_BALL -> drawDiscoBallFrame(canvas, width, height, focusCx, focusCy, focusW, focusMin, t, e)
            DiscoStyle.AMBIENT_GLOW -> drawAmbientGlowFrame(canvas, width, height, focusCx, focusCy, focusW, focusH, focusMin, t, e)
            DiscoStyle.NEON_RINGS -> drawNeonRingsFrame(canvas, width, height, focusCx, focusCy, focusMin, t, e)
        }
    }

    private fun drawPausedBackdrop(
        canvas: Canvas,
        width: Int,
        height: Int,
        cx: Float,
        cy: Float,
        minDim: Float,
        state: DiscoState
    ) {
        val radius = maxOf(width, height) * 0.7f
        bgPaint.shader = RadialGradient(
            cx,
            cy,
            radius,
            intArrayOf(
                if (state.enabled) Color.rgb(34, 24, 68) else Color.rgb(20, 24, 38),
                Color.rgb(9, 11, 20)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        ringPaint.shader = null
        ringPaint.color = if (state.enabled) Color.argb(95, 160, 120, 255) else Color.argb(60, 100, 130, 190)
        ringPaint.strokeWidth = minDim * 0.015f
        canvas.drawCircle(cx, cy, minDim * 0.24f, ringPaint)
    }

    private fun drawDiscoBallFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        cx: Float,
        focusCy: Float,
        focusW: Float,
        minDim: Float,
        t: Float,
        e: AudioEnergySnapshot
    ) {
        val cy = focusCy - minDim * 0.04f

        // Smooth shifting midnight club radial backdrop
        val baseHue = ((t * 24f) % 360f + 360f) % 360f
        val centerColor = hsvColor(baseHue, 0.75f, 0.28f + 0.22f * e.bass, 255)
        val midColor = hsvColor((baseHue + 55f) % 360f, 0.80f, 0.14f + 0.10f * e.overall, 255)
        bgPaint.shader = RadialGradient(
            cx,
            cy,
            maxOf(width, height) * 0.85f,
            intArrayOf(centerColor, midColor, Color.rgb(8, 7, 18)),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Sweeping spotlight beams
        val beamCount = 6
        val beamLen = maxOf(width, height) * 1.15f
        val beamHalfSpread = 0.12f + 0.06f * e.mid
        for (i in 0 until beamCount) {
            val angle = t * (0.65f + (i % 2) * 0.25f) + (i * (2f * PI.toFloat() / beamCount))
            val hue = (baseHue + i * 52f) % 360f
            val alpha = (42 + (58f * (0.4f * e.bass + 0.6f * e.beatPulse)).toInt()).coerceIn(24, 115)
            beamPaint.color = hsvColor(hue, 0.85f, 1.0f, alpha)

            beamPath.reset()
            beamPath.moveTo(cx, cy)
            beamPath.lineTo(cx + cos(angle - beamHalfSpread) * beamLen, cy + sin(angle - beamHalfSpread) * beamLen)
            beamPath.lineTo(cx + cos(angle + beamHalfSpread) * beamLen, cy + sin(angle + beamHalfSpread) * beamLen)
            beamPath.close()
            canvas.drawPath(beamPath, beamPaint)
        }

        // Orbiting bokeh light dots
        val dotCount = 18
        for (i in 0 until dotCount) {
            val orbitAngle = t * (0.4f + (i % 3) * 0.2f) + i * 0.7f
            val orbitRadius = minDim * (0.28f + 0.20f * ((i * 7 % 10) / 10f)) + minDim * 0.04f * e.bass
            val dx = cx + cos(orbitAngle) * orbitRadius * (focusW / minDim)
            val dy = cy + sin(orbitAngle * 1.15f) * orbitRadius * 0.72f
            val dotRadius = minDim * (0.014f + 0.018f * e.treble + 0.015f * e.beatPulse)
            val hue = (baseHue + i * 33f) % 360f
            fillPaint.shader = null
            fillPaint.color = hsvColor(hue, 0.78f, 1f, (110 + (120 * e.treble).toInt()).coerceIn(90, 235))
            canvas.drawCircle(dx, dy, dotRadius, fillPaint)
        }

        // Central mirrored disco ball
        val ballRadius = minDim * (0.165f + 0.025f * e.beatPulse)
        fillPaint.shader = RadialGradient(
            cx - ballRadius * 0.3f,
            cy - ballRadius * 0.3f,
            ballRadius * 1.3f,
            intArrayOf(Color.rgb(245, 245, 255), Color.rgb(155, 165, 200), Color.rgb(55, 58, 92)),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, ballRadius, fillPaint)
        fillPaint.shader = null

        // Facet highlights rotating across the sphere
        val rows = 5
        for (row in -rows..rows) {
            val yNorm = row / rows.toFloat()
            val rowY = cy + yNorm * ballRadius * 0.88f
            val rowHalfW = sqrt((1f - yNorm * yNorm).coerceAtLeast(0f)) * ballRadius * 0.9f
            val cols = 6
            for (col in 0 until cols) {
                val u = (((col / cols.toFloat()) + t * 0.18f) % 1f) * 2f - 1f
                val facetX = cx + u * rowHalfW
                val brightness = (0.55f + 0.45f * sin(t * 2.5f + row * 1.4f + col * 2.1f)).coerceIn(0.2f, 1f)
                val hue = (baseHue + (row + 5) * 24f + col * 38f) % 360f
                val facetAlpha = (95 + (150 * brightness * (0.5f + 0.5f * e.beatPulse)).toInt()).coerceIn(60, 245)
                fillPaint.color = hsvColor(hue, 0.65f, 1f, facetAlpha)
                val facetR = ballRadius * 0.095f * (0.65f + 0.35f * (1f - kotlin.math.abs(u)))
                canvas.drawCircle(facetX, rowY, facetR, fillPaint)
            }
        }

        // Subtle outer halo ring
        ringPaint.color = hsvColor((baseHue + 180f) % 360f, 0.8f, 1f, (110 + (120 * e.beatPulse).toInt()).coerceIn(80, 230))
        ringPaint.strokeWidth = minDim * (0.012f + 0.012f * e.bass)
        canvas.drawCircle(cx, cy, ballRadius * (1.28f + 0.14f * e.bass), ringPaint)
    }

    private fun drawAmbientGlowFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        cx: Float,
        cy: Float,
        focusW: Float,
        focusH: Float,
        minDim: Float,
        t: Float,
        e: AudioEnergySnapshot
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val baseHue = ((t * 20f) % 360f + 360f) % 360f

        bgPaint.shader = null
        bgPaint.color = Color.rgb(10, 9, 22)
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // 4 overlapping smooth aurora orbs centered in visible region
        for (i in 0 until 4) {
            val ox = cx + focusW * 0.28f * cos(t * (0.45f + i * 0.12f) + i * 1.7f)
            val oy = cy + focusH * 0.25f * sin(t * (0.38f + i * 0.11f) + i * 2.1f)
            val r = minDim * (0.42f + 0.16f * (if (i % 2 == 0) e.bass else e.mid) + 0.08f * e.beatPulse)
            val hue = (baseHue + i * 78f) % 360f
            val peakAlpha = (140 + (90 * (0.5f * e.overall + 0.5f * e.beatPulse)).toInt()).coerceIn(110, 235)
            fillPaint.shader = RadialGradient(
                ox,
                oy,
                r,
                intArrayOf(
                    hsvColor(hue, 0.85f, 1f, peakAlpha),
                    hsvColor((hue + 30f) % 360f, 0.9f, 0.8f, peakAlpha / 3),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(ox, oy, r, fillPaint)
        }
        fillPaint.shader = null
    }

    private fun drawNeonRingsFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        cx: Float,
        cy: Float,
        minDim: Float,
        t: Float,
        e: AudioEnergySnapshot
    ) {
        val baseHue = ((t * 32f) % 360f + 360f) % 360f

        bgPaint.shader = RadialGradient(
            cx,
            cy,
            maxOf(width, height) * 0.8f,
            intArrayOf(hsvColor(baseHue, 0.7f, 0.22f + 0.18f * e.bass, 255), Color.rgb(6, 8, 18)),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Radial EQ rays
        val rayCount = 16
        ringPaint.strokeWidth = minDim * 0.012f
        for (i in 0 until rayCount) {
            val angle = t * 0.5f + i * (2f * PI.toFloat() / rayCount)
            val bandEnergy = when (i % 3) {
                0 -> e.bass
                1 -> e.mid
                else -> e.treble
            }
            val innerR = minDim * 0.14f
            val outerR = minDim * (0.24f + 0.22f * bandEnergy + 0.06f * e.beatPulse)
            ringPaint.color = hsvColor((baseHue + i * 22f) % 360f, 0.9f, 1f, 200)
            canvas.drawLine(
                cx + cos(angle) * innerR,
                cy + sin(angle) * innerR,
                cx + cos(angle) * outerR,
                cy + sin(angle) * outerR,
                ringPaint
            )
        }

        // Concentric pulsing rings
        val bands = floatArrayOf(e.bass, e.mid, e.treble, e.beatPulse)
        for (idx in bands.indices) {
            val radius = minDim * (0.14f + idx * 0.085f + 0.045f * bands[idx])
            ringPaint.strokeWidth = minDim * (0.014f + 0.012f * bands[idx])
            ringPaint.color = hsvColor((baseHue + idx * 64f) % 360f, 0.88f, 1f, 225)
            canvas.drawCircle(cx, cy, radius, ringPaint)
        }
    }

    private fun hsvColor(hue: Float, sat: Float, value: Float, alpha: Int): Int {
        hsvScratch[0] = ((hue % 360f) + 360f) % 360f
        hsvScratch[1] = sat.coerceIn(0f, 1f)
        hsvScratch[2] = value.coerceIn(0f, 1f)
        return Color.HSVToColor(alpha.coerceIn(0, 255), hsvScratch)
    }
}
