package com.example.myvpn

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout

/**
 * Bottom tab bar you can press and hold: a glass lens grows under the finger and follows it
 * across the tabs, and the tab you let go on opens (a plain tap works the same way).
 *
 * Children are only drawn, never clicked: this view takes every touch itself.
 */
class SlideBar(context: Context) : FrameLayout(context) {
    var tabs = 3
    var current = 0
    var lens: View? = null
    var onHover: (Int) -> Unit = {}
    var onSelect: (Int) -> Unit = {}
    /** Asked every time before a vibration, so the setting applies instantly. */
    var haptics: () -> Boolean = { true }
    private var hover = -1
    private var lensSized = false

    private fun cellW(): Float = (width - paddingLeft - paddingRight) / tabs.toFloat()

    private fun indexAt(x: Float): Int {
        val cw = cellW()
        if (cw <= 0f) return current
        return ((x - paddingLeft) / cw).toInt().coerceIn(0, tabs - 1)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // The lens is a plain View. With match_parent inside a wrap_content chain it would grow to
        // the whole screen and drag the bar with it. Until the real bar height is known it measures 0.
        if (!lensSized) lens?.layoutParams?.height = 0
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val l = lens ?: return
        val cw = cellW().toInt()
        val ch = h - paddingTop - paddingBottom
        val lp = l.layoutParams
        if (cw > 0 && ch > 0 && (lp.width != cw || lp.height != ch)) {
            lp.width = cw
            lp.height = ch
            lensSized = true
            l.layoutParams = lp
        }
        l.translationX = current * cellW()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = true

    private fun follow(x: Float) {
        val l = lens ?: return
        val half = cellW() / 2f
        if (half <= 0f) return
        val cx = x.coerceIn(paddingLeft + half, width - paddingRight - half)
        l.translationX = cx - half - paddingLeft
        val idx = indexAt(x)
        if (idx != hover) {
            hover = idx
            onHover(idx)
            if (haptics()) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private fun settle(idx: Int, select: Boolean) {
        val l = lens
        hover = -1
        onHover(idx)
        if (l == null) {
            if (select && idx != current) onSelect(idx)
            return
        }
        l.animate().cancel()
        l.animate()
            .translationX(idx * cellW())
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(190)
            .setInterpolator(DecelerateInterpolator(1.6f))
            .withEndAction {
                if (select && idx != current) onSelect(idx)
            }
            .start()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                hover = current
                lens?.let { l ->
                    l.animate().cancel()
                    l.animate()
                        .scaleX(1.1f)
                        .scaleY(1.16f)
                        .setDuration(150)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
                follow(e.x)
            }
            MotionEvent.ACTION_MOVE -> follow(e.x)
            MotionEvent.ACTION_UP -> settle(indexAt(e.x), true)
            MotionEvent.ACTION_CANCEL -> settle(current, false)
        }
        return true
    }
}
