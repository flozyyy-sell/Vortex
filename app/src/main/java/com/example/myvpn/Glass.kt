package com.example.myvpn

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View

/**
 * iOS-style "liquid glass" surface.
 *
 * Layers (bottom to top): translucent tinted body, soft top sheen, bottom shade,
 * faint inner glow and a thin specular rim that is bright in the top-left and
 * bottom-right corners (this diagonal rim is what makes it read as glass).
 */
class GlassDrawable(
    private val tint: Int,
    private val radius: Float,
    private val oval: Boolean,
    private val ring: Int,
    private val density: Float,
    private val strong: Boolean
) : Drawable() {
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val outer = RectF()
    private val inner = RectF()
    private val ringRect = RectF()
    private var corner = 0f

    private fun mix(c: Int, to: Int, f: Float): Int = Color.argb(
        Color.alpha(c),
        (Color.red(c) + (Color.red(to) - Color.red(c)) * f).toInt(),
        (Color.green(c) + (Color.green(to) - Color.green(c)) * f).toInt(),
        (Color.blue(c) + (Color.blue(to) - Color.blue(c)) * f).toInt()
    )

    override fun onBoundsChange(b: Rect) {
        super.onBoundsChange(b)
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val l = b.left.toFloat()
        val t = b.top.toFloat()
        val r = b.right.toFloat()
        val bt = b.bottom.toFloat()
        val sw = density * 1.1f
        corner = minOf(radius, minOf(w, h) / 2f)
        outer.set(l + sw / 2f, t + sw / 2f, r - sw / 2f, bt - sw / 2f)
        inner.set(l + sw * 1.8f, t + sw * 1.8f, r - sw * 1.8f, bt - sw * 1.8f)
        ringRect.set(l + density, t + density, r - density, bt - density)

        body.shader = LinearGradient(
            0f, t, 0f, bt,
            mix(tint, Color.WHITE, 0.10f), mix(tint, Color.BLACK, 0.06f),
            Shader.TileMode.CLAMP
        )
        sheen.shader = LinearGradient(
            0f, t, 0f, t + h * 0.55f,
            Color.argb(if (strong) 96 else 58, 255, 255, 255), Color.argb(0, 255, 255, 255),
            Shader.TileMode.CLAMP
        )
        shade.shader = LinearGradient(
            0f, t + h * 0.5f, 0f, bt,
            Color.argb(0, 0, 0, 0), Color.argb(if (strong) 38 else 52, 0, 0, 0),
            Shader.TileMode.CLAMP
        )
        rim.strokeWidth = sw
        rim.shader = LinearGradient(
            l, t, r, bt,
            intArrayOf(
                Color.argb(215, 255, 255, 255), Color.argb(40, 255, 255, 255),
                Color.argb(28, 255, 255, 255), Color.argb(160, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.3f, 0.7f, 1f),
            Shader.TileMode.CLAMP
        )
        glow.strokeWidth = sw * 2f
        glow.color = Color.argb(26, 255, 255, 255)
        if (ring != 0) {
            ringPaint.color = ring
            ringPaint.strokeWidth = density * (if (Color.alpha(ring) == 255) 2f else 1f)
        }
    }

    private fun shape(c: Canvas, r: RectF, p: Paint) {
        if (oval) {
            c.drawOval(r, p)
        } else {
            val cr = minOf(corner, minOf(r.width(), r.height()) / 2f)
            c.drawRoundRect(r, cr, cr, p)
        }
    }

    override fun draw(canvas: Canvas) {
        if (outer.isEmpty()) return
        shape(canvas, outer, body)
        shape(canvas, outer, shade)
        shape(canvas, outer, sheen)
        shape(canvas, inner, glow)
        shape(canvas, outer, rim)
        if (ring != 0) shape(canvas, ringRect, ringPaint)
    }

    /** Shared by the drawable itself and by the blur wrapper that clips to the same shape. */
    fun outlineFor(w: Int, h: Int, outline: Outline) {
        if (oval) {
            outline.setOval(0, 0, w, h)
        } else {
            outline.setRoundRect(0, 0, w, h, minOf(radius, minOf(w, h) / 2f))
        }
    }

    override fun getOutline(outline: Outline) {
        outlineFor(bounds.width(), bounds.height(), outline)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Two big soft colour blobs behind the UI. Glass needs something colourful to
 * refract; on a flat dark background it just looks grey.
 */
class OrbOverlay(context: Context, private val color: Int) : View(context) {
    private val p1 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val p2 = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        p1.shader = RadialGradient(
            w * 0.95f, h * 0.10f, w * 0.95f,
            Color.argb(74, r, g, b), Color.argb(0, r, g, b),
            Shader.TileMode.CLAMP
        )
        p2.shader = RadialGradient(
            w * 0.02f, h * 0.64f, w * 0.85f,
            Color.argb(48, r, g, b), Color.argb(0, r, g, b),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p1)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p2)
    }
}
