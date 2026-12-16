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

internal fun Canvas.glass(r: RectF, p: Paint, fill: Int, d: Float) {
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

/**
 * Glass slider, a port of Lock Styles' LiquidSlider: 6 dp track, white capsule thumb. Held, the thumb swells 1.5x into
 * clear glass (chromatic edge) that refracts a magnified copy of the track; it squashes with speed.
 */
internal class GlassSlider(ctx: Context) : SeekBar(ctx) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glassLens = LiquidLens()
    private val phys = DampedDrag(this, 0f, 0f, 1f, 1.5f)
    var accent = 0xFF0A84FF.toInt()
    var spectrum: IntArray? = null
        set(v) { field = v; invalidate() }

    init { setPadding((28 * d).toInt(), 0, (28 * d).toInt(), 0); splitTrack = false; phys.snap(0f) }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        var v: android.view.ViewParent? = parent
        repeat(3) { (v as? android.view.ViewGroup)?.clipChildren = false; v = v?.parent }
        phys.snap(fraction())
    }

    override fun onDetachedFromWindow() {
        phys.stop()
        super.onDetachedFromWindow()
    }

    private fun fraction() = ((progress - min).toFloat() / (max - min).coerceAtLeast(1)).coerceIn(0f, 1f)

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (44 * d).toInt())

    override fun setPressed(pressed: Boolean) {
        val changed = pressed != isPressed
        super.setPressed(pressed)
        if (!changed) return
        if (pressed) phys.press() else phys.release()
    }

    override fun onDraw(canvas: Canvas) {
        val l = paddingLeft.toFloat()
        val r = width - paddingRight.toFloat()
        val tw = r - l
        val y = height / 2f
        phys.setTarget(fraction())
        val prog = phys.progress.coerceIn(0f, 1f)
        val press = phys.press
        val x = l + prog * tw
        val track = { c: Canvas ->
            p.style = Paint.Style.FILL
            p.shader = null
            p.color = 0x40808890
            c.drawRoundRect(l, y - 3 * d, r, y + 3 * d, 3 * d, 3 * d, p)
            p.color = progressTintList?.defaultColor ?: accent
            c.drawRoundRect(l, y - 3 * d, x, y + 3 * d, 3 * d, 3 * d, p)
            spectrum?.let {
                p.color = -1
                p.shader = LinearGradient(l, y, r, y, it, null, Shader.TileMode.CLAMP)
                c.drawRoundRect(l, y - 5 * d, r, y + 5 * d, 5 * d, 5 * d, p)
                p.shader = null
            }
            Unit
        }
        val vel = phys.velocity / 10f
        val sx = phys.scaleX / (1f - (vel * 0.75f).coerceIn(-0.2f, 0.2f))
        val sy = phys.scaleY * (1f - (vel * 0.25f).coerceIn(-0.2f, 0.2f))
        val cx = l + (tw * prog - 20 * d).coerceIn(-10 * d, tw - 30 * d) + 20 * d
        val kw = 40 * d * sx
        val kh = 24 * d * sy
        val knob = RectF(cx - kw / 2, y - kh / 2, cx + kw / 2, y + kh / 2)
        if (press > 0.02f) {
            canvas.save()
            glassLens.cut(canvas, knob)
            track(canvas)
            canvas.restore()
            val tsx = 2f / 3f + (1f - 2f / 3f) * press
            glassLens.draw(canvas, knob, 10 * d * press, 14 * d * press, true) { c ->
                c.save()
                c.scale(tsx, press, knob.centerX(), knob.centerY())
                track(c)
                c.restore()
            }
        } else {
            track(canvas)
        }
        p.style = Paint.Style.FILL
        p.color = Color.argb((255 * (1f - press)).toInt().coerceIn(0, 255), 255, 255, 255)
        p.setShadowLayer(4 * d, 0f, 1.5f * d, 0x0D000000)
        canvas.drawRoundRect(knob, kh / 2, kh / 2, p)
        p.clearShadowLayer()
        canvas.rim(knob, press, p, d)
        canvas.innerShadow(knob, 4 * d * press, press, p)
    }
}

/** Segmented row whose glass pill glides (and stretches) between items; it can also be dragged. */
internal class GlassSegments(ctx: Context) : LinearLayout(ctx) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var pos = 0f
    private var target = 0
    private var stretch = 0f
    /** 0 at rest, 1 when the pill is fully inflated like a bubble (mid travel / while dragged). */
    private var bulge = 0f
    private var downX = 0f
    private var dragging = false
    private var anim: ValueAnimator? = null

    init { setWillNotDraw(false); clipChildren = false }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // the bubble swells past the row, so the parents must not clip it
        var v: android.view.ViewParent? = parent
        repeat(3) { (v as? android.view.ViewGroup)?.clipChildren = false; v = v?.parent }
    }

    fun select(i: Int) {
        if (i == target) return
        target = i
        glide(i.toFloat())
    }

    private fun glide(to: Float) {
        anim?.cancel()
        if (!isLaidOut) { pos = to; invalidate(); return }
        val from = pos
        val b0 = bulge
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 520
            interpolator = Motion.spring
            addUpdateListener {
                val t = it.animatedValue as Float
                pos = from + (to - from) * t
                stretch = abs(to - from) * (t * (1 - t)).coerceAtLeast(0f)
                // swells quickly, holds while travelling, settles back at the end
                val tc = t.coerceIn(0f, 1f)
                bulge = maxOf(b0 * (1f - tc), kotlin.math.sin(Math.PI * tc).toFloat().coerceIn(0f, 1f))
                updateScales()
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(a: android.animation.Animator) { cancelled = true }
                override fun onAnimationEnd(a: android.animation.Animator) {
                    if (!cancelled) { bulge = 0f; stretch = 0f; updateScales(); invalidate() }
                }
            })
            start()
        }
    }

    private val glassLens = Lens()

    override fun dispatchDraw(canvas: Canvas) {
        if (childCount == 0) return super.dispatchDraw(canvas)
        val w = width.toFloat() / childCount
        val grow = stretch * w * 0.6f + bulge * w * 0.10f
        val lift = stretch * 4 * d + bulge * 6 * d
        val pill = RectF(pos * w + 3 * d - grow, 3 * d - lift, (pos + 1) * w - 3 * d + grow, height - 3 * d + lift)
        canvas.glass(RectF(0f, 0f, width.toFloat(), height.toFloat()), p, 0x2E808890, d)
        // at rest: full solid blue. Glass only while the pill is moving.
        if (anim?.isRunning != true && !dragging) {
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = 0xFF4C6FFF.toInt()
            canvas.drawRoundRect(pill, pill.height() / 2, pill.height() / 2, p)
            return super.dispatchDraw(canvas)
        }
        postInvalidateOnAnimation()
        canvas.save()
        glassLens.cut(canvas, pill)
        super.dispatchDraw(canvas)
        canvas.restore()
        // the solid blue melts away as the bubble inflates (no pop between rest and glass)
        val blue = (1f - bulge * 2f).coerceIn(0f, 1f)
        if (blue > 0f) {
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = Color.argb((blue * 255).toInt(), 0x4C, 0x6F, 0xFF)
            canvas.drawRoundRect(pill, pill.height() / 2, pill.height() / 2, p)
        }
        glassLens.draw(canvas, pill) { c ->
            // no tint at all: the track shows through, only icons / text are magnified, like looking through a drop of glass
            val zoom = 1f + 0.18f * bulge
            c.scale(zoom, zoom, pill.centerX(), pill.centerY())
            for (i in 0 until childCount) {
                val t = getChildAt(i) as android.widget.TextView
                val text = Paint(t.paint).apply { color = t.currentTextColor; textAlign = Paint.Align.CENTER }
                (t.compoundDrawables[1] as? TabIcon)?.let {
                    c.save()
                    c.translate(t.left + (t.width - it.bounds.width()) / 2f, t.top + (t.height - it.bounds.height()) / 2f)
                    it.draw(c)
                    c.restore()
                }
                c.drawText(t.text.toString(), t.left + t.width / 2f, t.top + t.height / 2f - (text.ascent() + text.descent()) / 2, text)
            }
        }
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, pill.top, 0f, pill.bottom, intArrayOf(0x44FFFFFF, 0x0CFFFFFF, 0x1EFFFFFF), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(pill, pill.height() / 2, pill.height() / 2, p)
        p.shader = null
        canvas.glass(pill, p, 0, d)
    }

    /** The items the bubble passes over swell a little, so the whole row feels alive. */
    private fun updateScales() {
        for (i in 0 until childCount) {
            val prox = (1f - abs(pos - i)).coerceIn(0f, 1f)
            val s = 1f + 0.16f * bulge * prox
            getChildAt(i).apply { scaleX = s; scaleY = s }
        }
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
            MotionEvent.ACTION_MOVE -> { dragging = true; anim?.cancel(); pos = at; stretch = 0.15f; bulge += (1f - bulge) * 0.3f; updateScales(); invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val i = at.roundToInt()
                dragging = false
                stretch = 0f
                glide(target.toFloat())
                getChildAt(i).performClick()
            }
        }
        return true
    }
}
