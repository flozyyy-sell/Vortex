package com.example.myvpn

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * A tiny, heavily downscaled copy of everything that sits behind the UI (background gradient
 * and the colour blobs). Glass surfaces draw it upscaled, which is what makes them frosted:
 * one cheap bitmap instead of a real blur per card.
 */
object GlassBackdrop {
    @JvmField var bitmap: Bitmap? = null
    @JvmField var w = 0
    @JvmField var h = 0
    @JvmField var ox = 0
    @JvmField var oy = 0
    @JvmField var time = 0f
}

/**
 * Big soft-coloured capsules and a circle drifting slowly behind the UI, like in the
 * liquid-glass reference. They are drawn crisp here and, downscaled, into [GlassBackdrop].
 */
class BlobOverlay(
    context: Context,
    private val colors: IntArray,
    private val backdrop: Drawable,
    private val onTick: () -> Unit
) : View(context) {
    private val n = colors.size
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rect = RectF()
    private val loc = IntArray(2)
    private val lenF = floatArrayOf(0.95f, 0.80f, 0.56f, 0.90f, 0.70f, 0.60f)
    private val thkF = floatArrayOf(0.34f, 0.30f, 0.56f, 0.36f, 0.28f, 0.50f)
    private val bx = floatArrayOf(0.88f, 0.12f, 0.22f, 0.92f, 0.50f, 0.04f)
    private val by = floatArrayOf(0.12f, 0.36f, 0.62f, 0.80f, 0.96f, 0.90f)
    private val spd = floatArrayOf(0.31f, 0.23f, 0.27f, 0.19f, 0.35f, 0.25f)
    private val rot = floatArrayOf(-28f, 24f, 0f, 38f, -50f, 15f)

    private var small: Bitmap? = null
    private var smallCanvas: Canvas? = null
    private var frames = 0
    private var lastFrame = 0L
    private val choreographer by lazy { Choreographer.getInstance() }
    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow) return
            val dt = if (lastFrame == 0L) 0f else ((frameTimeNanos - lastFrame) / 1e9f).coerceIn(0f, .05f)
            lastFrame = frameTimeNanos
            GlassBackdrop.time += dt
            frames++
            if (frames % 2 == 0) {
                renderBackdrop()
                onTick()
            }
            invalidate()
            choreographer.postFrameCallback(this)
        }
    }

    private fun drawBlobs(c: Canvas, w: Float, h: Float) {
        val t = GlassBackdrop.time
        for (i in 0 until n) {
            val k = i % 6
            val cx = (bx[k] + 0.10f * sin(t * spd[k] + i * 1.7f)) * w
            val cy = (by[k] + 0.07f * cos(t * spd[k] * 0.8f + i * 2.3f)) * h
            val len = lenF[k] * w
            val thk = thkF[k] * w
            c.save()
            c.translate(cx, cy)
            c.rotate(rot[k] + 14f * sin(t * spd[k] * 0.7f + i))
            rect.set(-len / 2f, -thk / 2f, len / 2f, thk / 2f)
            paint.color = colors[i]
            paint.alpha = 190
            c.drawRoundRect(rect, thk / 2f, thk / 2f, paint)
            c.restore()
        }
    }

    private fun renderBackdrop() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val sw = max(8, w / 14)
        val sh = max(8, h / 14)
        var bmp = GlassBackdrop.bitmap
        if (bmp == null || bmp.width != sw || bmp.height != sh) {
            bmp = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
            GlassBackdrop.bitmap = bmp
        }
        GlassBackdrop.w = w
        GlassBackdrop.h = h
        if (small !== bmp) {
            small = bmp
            smallCanvas = Canvas(bmp)
        }
        val c = smallCanvas ?: return
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        c.save()
        c.scale(sw / w.toFloat(), sh / h.toFloat())
        backdrop.setBounds(0, 0, w, h)
        backdrop.draw(c)
        drawBlobs(c, w.toFloat(), h.toFloat())
        c.restore()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        renderBackdrop()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        getLocationInWindow(loc)
        GlassBackdrop.ox = loc[0]
        GlassBackdrop.oy = loc[1]
        drawBlobs(canvas, width.toFloat(), height.toFloat())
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
