package com.example.myvpn

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Animated background particles. One view, several looks:
 * embers (rising sparks), petals (falling sakura), rain (matrix code),
 * stars (twinkle + shooting star), fireflies, bubbles.
 */
class FxOverlay(context: Context, private val kind: String, private val accent: Int) : View(context) {
    private val d = context.resources.displayMetrics.density
    private val rnd = java.util.Random(1337)
    private val n = when (kind) {
        "stars" -> 70
        "embers" -> 44
        "petals" -> 26
        "fireflies" -> 26
        "bubbles" -> 24
        else -> 30
    }
    private val xs = FloatArray(n) { rnd.nextFloat() }
    private val ys = FloatArray(n) { rnd.nextFloat() }
    private val sz = FloatArray(n) { 0.5f + rnd.nextFloat() }
    private val sp = FloatArray(n) { 0.04f + rnd.nextFloat() * 0.10f }
    private val ph = FloatArray(n) { rnd.nextFloat() * 6.2832f }
    private val colHead = FloatArray(64) { -rnd.nextFloat() * 30f }
    private val colSpeed = FloatArray(64) { 5f + rnd.nextFloat() * 9f }
    private val glyphs = "01ABCDEFGHJKLMNPRSTUVXYZ0123456789<>+=*".toCharArray()
    private val light = Color.rgb(
        (Color.red(accent) + (255 - Color.red(accent)) * 0.45f).toInt(),
        (Color.green(accent) + (255 - Color.green(accent)) * 0.45f).toInt(),
        (Color.blue(accent) + (255 - Color.blue(accent)) * 0.45f).toInt()
    )

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ps = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; textSize = 12f * d }
    private val oval = RectF()

    private var t = 0f
    private var nextShoot = 3f
    private var shootAt = -1f
    private var shX = 0f
    private var shY = 0f
    private var lastFrame = 0L
    private val choreographer by lazy { Choreographer.getInstance() }
    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow || visibility != VISIBLE) return
            val dt = if (lastFrame == 0L) 0f else ((frameTimeNanos - lastFrame) / 1e9f).coerceIn(0f, .05f)
            lastFrame = frameTimeNanos
            step(dt)
            invalidate()
            choreographer.postFrameCallback(this)
        }
    }

    private fun step(dt: Float) {
        t += dt
        when (kind) {
            "embers" -> for (i in 0 until n) {
                ys[i] -= sp[i] * 1.6f * dt
                xs[i] += sin(t * 1.3f + ph[i]) * 0.03f * dt
                if (ys[i] < -0.05f) { ys[i] = 1.05f; xs[i] = rnd.nextFloat() }
            }
            "petals" -> for (i in 0 until n) {
                ys[i] += (sp[i] * 0.75f + 0.02f) * dt
                xs[i] += (sin(t * 0.9f + ph[i]) * 0.045f + 0.012f) * dt
                if (ys[i] > 1.06f) { ys[i] = -0.06f; xs[i] = rnd.nextFloat() }
                if (xs[i] > 1.06f) xs[i] = -0.06f
            }
            "rain" -> {
                val rows = height / (14f * d)
                for (c in 0 until 64) {
                    colHead[c] += colSpeed[c] * dt
                    if (colHead[c] - 14f > rows) colHead[c] = -rnd.nextFloat() * 20f
                }
            }
            "fireflies" -> for (i in 0 until n) {
                ph[i] += sin(t * 0.7f + i) * 1.4f * dt
                xs[i] += cos(ph[i]) * sp[i] * 0.5f * dt
                ys[i] += sin(ph[i]) * sp[i] * 0.5f * dt
                if (xs[i] < -0.05f) xs[i] = 1.05f
                if (xs[i] > 1.05f) xs[i] = -0.05f
                if (ys[i] < -0.05f) ys[i] = 1.05f
                if (ys[i] > 1.05f) ys[i] = -0.05f
            }
            "bubbles" -> for (i in 0 until n) {
                ys[i] -= sp[i] * 0.9f * dt
                xs[i] += sin(t * 0.8f + ph[i]) * 0.012f * dt
                if (ys[i] < -0.1f) { ys[i] = 1.1f; xs[i] = rnd.nextFloat() }
            }
            "stars" -> {
                if (shootAt < 0f && t > nextShoot) {
                    shootAt = t
                    shX = 0.35f + rnd.nextFloat() * 0.6f
                    shY = rnd.nextFloat() * 0.35f
                }
                if (shootAt >= 0f && t - shootAt > 1.0f) {
                    shootAt = -1f
                    nextShoot = t + 4f + rnd.nextFloat() * 6f
                }
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        when (kind) {
            "embers" -> for (i in 0 until n) {
                val x = xs[i] * w
                val y = ys[i] * h
                val flick = 0.55f + 0.45f * sin(t * (2.5f + sp[i] * 20f) + ph[i])
                val fade = ys[i].coerceIn(0f, 1f)
                val a = (flick * (0.25f + 0.75f * fade) * 230f).toInt().coerceIn(0, 255)
                val r = (1.2f + sz[i] * 1.4f) * d
                p.color = if (i % 3 == 0) Color.rgb(255, 214, 120) else accent
                p.alpha = a
                canvas.drawCircle(x, y, r, p)
                p.alpha = a / 4
                canvas.drawCircle(x, y, r * 3.4f, p)
            }
            "petals" -> for (i in 0 until n) {
                val x = xs[i] * w
                val y = ys[i] * h
                val rr = (4f + sz[i] * 4f) * d
                canvas.save()
                canvas.rotate((t * (22f + sp[i] * 120f) * (if (i % 2 == 0) 1f else -1f) + ph[i] * 57f) % 360f, x, y)
                oval.set(x - rr, y - rr * 0.55f, x + rr, y + rr * 0.55f)
                p.color = if (i % 2 == 0) accent else light
                p.alpha = 175
                canvas.drawOval(oval, p)
                canvas.restore()
            }
            "rain" -> {
                val cell = 14f * d
                val cols = (w / cell).toInt().coerceAtMost(64)
                for (c in 0 until cols) {
                    val head = colHead[c]
                    val x = c * cell + cell * 0.1f
                    for (k in 0 until 12) {
                        val row = head - k
                        val y = row * cell
                        if (y < 0f || y > h + cell) continue
                        val idx = (c * 131 + floor(row).toInt() * 17 + (t * 3f).toInt() * (c % 3 + 1)) and 0x7fffffff
                        pt.color = if (k == 0) Color.WHITE else accent
                        pt.alpha = if (k == 0) 150 else (95f * (1f - k / 12f)).toInt()
                        canvas.drawText(glyphs, idx % glyphs.size, 1, x, y, pt)
                    }
                }
            }
            "stars" -> {
                for (i in 0 until n) {
                    val tw = 0.5f + 0.5f * sin(t * (0.8f + sp[i] * 14f) + ph[i])
                    p.color = if (i % 5 == 0) accent else Color.WHITE
                    p.alpha = (50f + 190f * tw).toInt()
                    canvas.drawCircle(xs[i] * w, ys[i] * h, (0.5f + sz[i] * 0.8f) * d, p)
                }
                if (shootAt >= 0f) {
                    val pr = (t - shootAt).coerceIn(0f, 1f)
                    val hx = (shX - pr * 0.45f) * w
                    val hy = (shY + pr * 0.30f) * h
                    for (k in 0 until 9) {
                        val a = (1f - k / 9f) * (1f - pr * 0.5f)
                        p.color = Color.WHITE
                        p.alpha = (210f * a).toInt()
                        canvas.drawCircle(hx + k * 0.012f * w, hy - k * 0.008f * h, (1.8f - k * 0.15f).coerceAtLeast(0.4f) * d, p)
                    }
                }
            }
            "fireflies" -> for (i in 0 until n) {
                val x = xs[i] * w
                val y = ys[i] * h
                val pulse = 0.5f + 0.5f * sin(t * (1.1f + sp[i] * 8f) + ph[i] * 3f)
                p.color = accent
                p.alpha = (70f * pulse).toInt()
                canvas.drawCircle(x, y, (5f + sz[i] * 3f) * d, p)
                p.color = Color.WHITE
                p.alpha = (40f + 190f * pulse).toInt()
                canvas.drawCircle(x, y, (1.0f + sz[i] * 0.7f) * d, p)
            }
            "bubbles" -> for (i in 0 until n) {
                val x = xs[i] * w
                val y = ys[i] * h
                val r = (3f + sz[i] * 7f) * d
                p.color = accent
                p.alpha = 22
                canvas.drawCircle(x, y, r, p)
                ps.color = accent
                ps.alpha = 120
                ps.strokeWidth = 1.1f * d
                canvas.drawCircle(x, y, r, ps)
                p.color = Color.WHITE
                p.alpha = 150
                canvas.drawCircle(x - r * 0.35f, y - r * 0.35f, r * 0.16f, p)
            }
        }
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
