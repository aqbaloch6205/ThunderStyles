package com.thunder.styles

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.LinearLayout
import android.widget.SeekBar
import kotlin.math.abs
import kotlin.math.roundToInt

private fun Canvas.glass(r: RectF, p: Paint, fill: Int, d: Float) {
    val radius = r.height() / 2
    p.style = Paint.Style.FILL
    p.shader = null
    p.color = fill
    drawRoundRect(r, radius, radius, p)
    p.style = Paint.Style.STROKE
    p.strokeWidth = 1.5f * d
    p.color = Color.WHITE
    p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, intArrayOf(-1, 0x22FFFFFF, 0xCCFFFFFF.toInt()), null, Shader.TileMode.CLAMP)
    drawRoundRect(r, radius, radius, p)
    p.shader = null
}

internal fun glassButton(fill: Int, d: Float): Drawable = GradientDrawable(
    GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(fill or 0x18000000, fill)
).apply { cornerRadius = 18 * d; setStroke(d.roundToInt(), 0x99FFFFFF.toInt()) }

/** White capsule at rest; grows into a clear lens while held. */
internal class GlassSlider(ctx: Context) : SeekBar(ctx) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lens = 0f
    private var anim: ValueAnimator? = null

    init { setPadding((28 * d).toInt(), 0, (28 * d).toInt(), 0); splitTrack = false }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (44 * d).toInt())

    override fun setPressed(pressed: Boolean) {
        val changed = pressed != isPressed
        super.setPressed(pressed)
        if (!changed) return
        anim?.cancel()
        anim = ValueAnimator.ofFloat(lens, if (pressed) 1f else 0f).apply {
            duration = 260
            interpolator = Motion.spring
            addUpdateListener { lens = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val l = paddingLeft.toFloat()
        val r = width - paddingRight.toFloat()
        val y = height / 2f
        val x = l + (r - l) * (progress - min) / (max - min).coerceAtLeast(1)
        p.style = Paint.Style.FILL
        p.color = 0x40808890
        canvas.drawRoundRect(l, y - 3 * d, r, y + 3 * d, 3 * d, 3 * d, p)
        p.color = 0xFF0A84FF.toInt()
        canvas.drawRoundRect(l, y - 3 * d, x, y + 3 * d, 3 * d, 3 * d, p)
        val hw = (20 + 6 * lens) * d
        val hh = (12 + 5 * lens) * d
        val alpha = (255 * (1 - 0.85f * lens)).toInt().coerceIn(0, 255)
        canvas.glass(RectF(x - hw, y - hh, x + hw, y + hh), p, Color.argb(alpha, 255, 255, 255), d)
    }
}

/** Segmented row whose glass pill glides (and stretches) between items; it can also be dragged. */
internal class GlassSegments(ctx: Context) : LinearLayout(ctx) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var pos = 0f
    private var target = 0
    private var stretch = 0f
    private var downX = 0f
    private var anim: ValueAnimator? = null

    init { setWillNotDraw(false) }

    fun select(i: Int) {
        if (i == target) return
        target = i
        glide(i.toFloat())
    }

    private fun glide(to: Float) {
        anim?.cancel()
        if (!isLaidOut) { pos = to; invalidate(); return }
        val from = pos
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420
            interpolator = Motion.spring
            addUpdateListener {
                val t = it.animatedValue as Float
                pos = from + (to - from) * t
                stretch = abs(to - from) * (t * (1 - t)).coerceAtLeast(0f)
                invalidate()
            }
            start()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (childCount > 0) {
            val w = width.toFloat() / childCount
            val grow = stretch * w * 0.6f
            canvas.glass(RectF(pos * w + 3 * d - grow, 2 * d, (pos + 1) * w - 3 * d + grow, height - 2 * d), p, 0x664C9BFF, d)
        }
        super.dispatchDraw(canvas)
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) downX = e.x
        val drag = e.actionMasked == MotionEvent.ACTION_MOVE && abs(e.x - downX) > ViewConfiguration.get(context).scaledTouchSlop
        if (drag) parent.requestDisallowInterceptTouchEvent(true)
        return drag
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val at = (e.x / width * childCount - 0.5f).coerceIn(0f, childCount - 1f)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> { anim?.cancel(); pos = at; stretch = 0.15f; invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val i = at.roundToInt()
                stretch = 0f
                glide(target.toFloat())
                getChildAt(i).performClick()
            }
        }
        return true
    }
}
