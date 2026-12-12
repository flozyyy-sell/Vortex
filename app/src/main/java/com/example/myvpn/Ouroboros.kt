package com.example.myvpn

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * White serpent that crawls around the power button and bites its own tail.
 * Tapered scaly body, lit from the top-left, slithering wave, flicking tongue.
 */
class OuroborosOverlay(context: Context, private val fast: Boolean = false) : View(context) {
    private val d = context.resources.displayMetrics.density
    private val twoPi = (2.0 * Math.PI).toFloat()
    private val halfPi = (Math.PI / 2.0).toFloat()
    private val count = 150

    private fun fillPaint(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = c }
    private val body = fillPaint(Color.rgb(229, 232, 240))
    private val shade = fillPaint(Color.argb(150, 120, 128, 150))
    private val light = fillPaint(Color.argb(235, 255, 255, 255))
    private val dots = fillPaint(Color.argb(72, 16, 20, 32))
    private val dark = fillPaint(Color.rgb(10, 12, 18))
    private val band = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Color.argb(64, 16, 20, 32); strokeWidth = d * 0.9f
    }
    private val tongue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        color = Color.rgb(255, 96, 118); strokeWidth = d * 1.2f
    }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE }

    private val headPath = Path()
    private val oval = RectF()
    private val px = FloatArray(count + 1)
    private val py = FloatArray(count + 1)
    private val cs = FloatArray(count + 1)
    private val sn = FloatArray(count + 1)
    private val hw = FloatArray(count + 1)

    private var phase = 0f
    private var wave = 0f
    private var lastFrame = 0L
    private val choreographer by lazy { Choreographer.getInstance() }
    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow || visibility != VISIBLE) return
            val dt = if (lastFrame == 0L) 0f else ((frameTimeNanos - lastFrame) / 1e9f).coerceIn(0f, .05f)
            lastFrame = frameTimeNanos
            phase = (phase + dt * (if (fast) 54f else 26f)) % 360f
            wave += dt * 3.2f
            invalidate()
            choreographer.postFrameCallback(this)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val base = 101f * d
        // Gap between the snout and the tip of the tail is ~15dp: the head "bites" the tail.
        val sweep = twoPi - (15f * d) / base
        val start = Math.toRadians(phase.toDouble()).toFloat()

        // soft halo
        halo.strokeWidth = 26f * d; halo.alpha = 10
        canvas.drawCircle(cx, cy, base, halo)
        halo.strokeWidth = 15f * d; halo.alpha = 18
        canvas.drawCircle(cx, cy, base, halo)

        // geometry: tail (s = 0) -> head (s = 1)
        for (i in 0..count) {
            val s = i / count.toFloat()
            val ang = start + sweep * s
            val c = cos(ang)
            val sg = sin(ang)
            val wob = d * 1.6f * sin(s * 12.566f - wave) * (0.3f + 0.7f * s)
            val r = base + wob
            px[i] = cx + c * r
            py[i] = cy + sg * r
            cs[i] = c
            sn[i] = sg
            val a = (s / 0.5f).coerceIn(0f, 1f)
            val taper = a * a * (3f - 2f * a)
            val neck = ((s - 0.82f) / 0.13f).coerceIn(0f, 1f)
            hw[i] = d * (0.5f + 5.4f * taper) * (1f - 0.22f * neck)
        }

        // body, then shadow side (bottom-right), then highlight (top-left)
        for (i in 0..count) canvas.drawCircle(px[i], py[i], hw[i], body)
        for (i in 0..count) canvas.drawCircle(px[i] + 0.26f * hw[i], py[i] + 0.34f * hw[i], hw[i] * 0.5f, shade)
        for (i in 0..count) canvas.drawCircle(px[i] - 0.30f * hw[i], py[i] - 0.40f * hw[i], hw[i] * 0.32f, light)

        // scale pattern: diamonds and cross bands
        var i = 4
        while (i < count - 6) {
            if (hw[i] > 2.6f * d) {
                if ((i / 4) % 2 == 0) {
                    canvas.drawCircle(px[i], py[i], hw[i] * 0.30f, dots)
                } else {
                    canvas.drawLine(
                        px[i] - cs[i] * hw[i] * 0.85f, py[i] - sn[i] * hw[i] * 0.85f,
                        px[i] + cs[i] * hw[i] * 0.85f, py[i] + sn[i] * hw[i] * 0.85f, band
                    )
                }
            }
            i += 4
        }

        // head
        canvas.save()
        canvas.translate(px[count], py[count])
        canvas.rotate(Math.toDegrees((start + sweep + halfPi).toDouble()).toFloat())
        headPath.reset()
        headPath.moveTo(-9f * d, -4.4f * d)
        headPath.cubicTo(-3f * d, -9.2f * d, 5.5f * d, -7.6f * d, 11.5f * d, -2.7f * d)
        headPath.quadTo(14f * d, 0f, 11.5f * d, 2.7f * d)
        headPath.cubicTo(5.5f * d, 7.6f * d, -3f * d, 9.2f * d, -9f * d, 4.4f * d)
        headPath.close()
        canvas.drawPath(headPath, body)
        oval.set(-4f * d, 2.2f * d, 8f * d, 6.4f * d)
        canvas.drawOval(oval, shade)
        oval.set(-5f * d, -6.2f * d, 6f * d, -2.2f * d)
        canvas.drawOval(oval, light)
        // eyes + nostrils
        canvas.drawCircle(5.5f * d, -4.0f * d, 1.9f * d, dark)
        canvas.drawCircle(5.5f * d, 4.0f * d, 1.9f * d, dark)
        canvas.drawCircle(5.0f * d, -4.5f * d, 0.6f * d, light)
        canvas.drawCircle(5.0f * d, 3.5f * d, 0.6f * d, light)
        canvas.drawCircle(10.3f * d, -1.1f * d, 0.7f * d, dark)
        canvas.drawCircle(10.3f * d, 1.1f * d, 0.7f * d, dark)
        // tongue flick
        val ext = max(0f, sin(wave * 1.9f))
        if (ext > 0.05f) {
            val x0 = 13.2f * d
            val x1 = x0 + ext * 6f * d
            canvas.drawLine(x0, 0f, x1, 0f, tongue)
            canvas.drawLine(x1, 0f, x1 + ext * 2.4f * d, -ext * 1.8f * d, tongue)
            canvas.drawLine(x1, 0f, x1 + ext * 2.4f * d, ext * 1.8f * d, tongue)
        }
        canvas.restore()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isClickable = false
        isFocusable = false
        choreographer.postFrameCallback(callback)
    }

    override fun onDetachedFromWindow() {
        choreographer.removeFrameCallback(callback)
        lastFrame = 0L
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent?) = false
}
