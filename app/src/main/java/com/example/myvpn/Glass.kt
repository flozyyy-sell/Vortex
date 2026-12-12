package com.example.myvpn

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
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
 * Layers (bottom to top): frosted copy of the blurred backdrop (see [GlassBackdrop]),
 * a light wash, translucent tint, bottom shade, bottom caustic glow, top sheen,
 * inner bevel, a specular highlight that follows the phone tilt, an occasional
 * glare sweep, and a thin specular rim that is bright in the top-left and bottom-right.
 */
class GlassDrawable(
    private val tint: Int,
    private val radius: Float,
    private val oval: Boolean,
    private val ring: Int,
    private val density: Float,
    private val strong: Boolean,
    private val useBackdrop: Boolean = true
) : Drawable() {
    private val backPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = true
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.35f) })
    }
    private val wash = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(if (strong) 0 else 22, 255, 255, 255) }
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val caustic = Paint(Paint.ANTI_ALIAS_FLAG)
    private val spec = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glarePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bevel = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val outer = RectF()
    private val inner = RectF()
    private val ringRect = RectF()
    private val specM = Matrix()
    private val glareM = Matrix()
    private val backM = Matrix()
    private val loc = IntArray(2)
    private var specShader: Shader? = null
    private var glareShader: Shader? = null
    private var backShader: BitmapShader? = null
    private var backBitmap: Bitmap? = null
    private var corner = 0f
    private var bw = 0f
    private var bh = 0f
    private var tiltX = 0f
    private var tiltY = 0f
    private var glare = -1f

    /** Phone tilt, each axis in -1..1. Moves the specular highlight. */
    fun tilt(x: Float, y: Float) {
        tiltX = x
        tiltY = y
        invalidateSelf()
    }

    /** Glare sweep position 0..1, anything outside hides it. */
    fun sweep(g: Float) {
        glare = g
        invalidateSelf()
    }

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
        bw = w
        bh = h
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
            Color.argb(if (strong) 84 else 46, 255, 255, 255), Color.argb(0, 255, 255, 255),
            Shader.TileMode.CLAMP
        )
        shade.shader = LinearGradient(
            0f, t + h * 0.5f, 0f, bt,
            Color.argb(0, 0, 0, 0), Color.argb(if (strong) 38 else 44, 0, 0, 0),
            Shader.TileMode.CLAMP
        )
        // light bouncing around inside the glass, bottom edge
        caustic.shader = RadialGradient(
            (l + r) / 2f, bt, maxOf(h * 1.1f, w * 0.45f),
            Color.argb(if (strong) 78 else 40, 255, 255, 255), Color.argb(0, 255, 255, 255),
            Shader.TileMode.CLAMP
        )
        // tilt-driven specular highlight: rests in the top-left corner, slides with the phone
        val sh = RadialGradient(
            l + w * 0.3f, t + h * 0.15f, maxOf(w, h) * 0.5f,
            Color.argb(if (strong) 96 else 54, 255, 255, 255), Color.argb(0, 255, 255, 255),
            Shader.TileMode.CLAMP
        )
        spec.shader = sh
        specShader = sh
        // glare band that sweeps across now and then
        val gl = LinearGradient(
            l, t, l + w * 0.5f, t + h * 0.18f,
            intArrayOf(
                Color.argb(0, 255, 255, 255),
                Color.argb(if (strong) 130 else 84, 255, 255, 255),
                Color.argb(0, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        glarePaint.shader = gl
        glareShader = gl

        bevel.strokeWidth = sw * 2.6f
        bevel.shader = LinearGradient(
            l, t, r, bt,
            intArrayOf(
                Color.argb(84, 255, 255, 255), Color.argb(0, 255, 255, 255),
                Color.argb(0, 255, 255, 255), Color.argb(56, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.35f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        rim.strokeWidth = sw
        rim.shader = LinearGradient(
            l, t, r, bt,
            intArrayOf(
                Color.argb(220, 255, 255, 255), Color.argb(40, 255, 255, 255),
                Color.argb(28, 255, 255, 255), Color.argb(165, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.3f, 0.7f, 1f),
            Shader.TileMode.CLAMP
        )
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

    /** Frosted glass: the blurred scene that sits behind the UI, cropped to where this surface is on screen. */
    private fun drawBackdrop(canvas: Canvas) {
        if (!useBackdrop) return
        val bmp = GlassBackdrop.bitmap ?: return
        val v = callback as? View ?: return
        if (backBitmap !== bmp) {
            val s = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            backShader = s
            backBitmap = bmp
            backPaint.shader = s
        }
        v.getLocationInWindow(loc)
        backM.setScale(GlassBackdrop.w / bmp.width.toFloat(), GlassBackdrop.h / bmp.height.toFloat())
        backM.postTranslate((GlassBackdrop.ox - loc[0]).toFloat(), (GlassBackdrop.oy - loc[1]).toFloat())
        backShader?.setLocalMatrix(backM)
        shape(canvas, outer, backPaint)
    }

    override fun draw(canvas: Canvas) {
        if (outer.isEmpty()) return
        drawBackdrop(canvas)
        shape(canvas, outer, wash)
        shape(canvas, outer, body)
        shape(canvas, outer, shade)
        shape(canvas, outer, caustic)
        shape(canvas, outer, sheen)
        shape(canvas, inner, bevel)
        specShader?.let {
            specM.setTranslate(tiltX * bw * 0.32f, tiltY * bh * 0.42f)
            it.setLocalMatrix(specM)
        }
        shape(canvas, outer, spec)
        if (glare >= 0f && glare <= 1.1f) {
            glareShader?.let {
                glareM.setTranslate(-bw * 0.6f + glare * bw * 1.9f, 0f)
                it.setLocalMatrix(glareM)
            }
            shape(canvas, outer, glarePaint)
        }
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

/** Kept for compatibility, no longer used by the main screen (see BlobOverlay). */
class OrbOverlay(context: Context, private val color: Int, private val color2: Int = color) : View(context) {
    private val p1 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val p2 = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        p1.shader = RadialGradient(
            w * 0.95f, h * 0.10f, w * 0.95f,
            Color.argb(74, Color.red(color), Color.green(color), Color.blue(color)),
            Color.argb(0, Color.red(color), Color.green(color), Color.blue(color)),
            Shader.TileMode.CLAMP
        )
        p2.shader = RadialGradient(
            w * 0.02f, h * 0.64f, w * 0.85f,
            Color.argb(52, Color.red(color2), Color.green(color2), Color.blue(color2)),
            Color.argb(0, Color.red(color2), Color.green(color2), Color.blue(color2)),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p1)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p2)
    }
}
