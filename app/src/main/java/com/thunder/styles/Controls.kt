package com.thunder.styles

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Pill segment (tabs, Light / Dark, Home / Lock / Both). The selected pill slides to the new tab and the labels
 * cross-fade, instead of switching instantly.
 */
internal class Segment(
    ctx: Context,
    labels: List<String>,
    private val pal: Pal,
    fill: Boolean = true,
    track: Int = pal.chip,
    private val onPick: (Int) -> Unit
) : LinearLayout(ctx) {
    private val items = ArrayList<TextView>()
    private val trackBg = ctx.rounded(track, 100)
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.accent }
    private val rect = RectF()
    private var idle = pal.sub
    private var dispL = 0f
    private var dispR = 0f
    private var placed = false
    private var anim: ValueAnimator? = null

    var index: Int = 0
        private set

    init {
        orientation = HORIZONTAL
        background = trackBg
        setPadding(ctx.dp(3), ctx.dp(3), ctx.dp(3), ctx.dp(3))
        labels.forEachIndexed { i, s ->
            val t = TextView(ctx).apply {
                text = s
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
                setSingleLine()
                gravity = Gravity.CENTER
                minHeight = ctx.dp(38)
                setPadding(ctx.dp(16), 0, ctx.dp(16), 0)
                setOnClickListener { if (index != i) select(i, true) }
            }
            if (fill) addView(t, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            else addView(t, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            items.add(t)
        }
        recolor()
    }

    /** Re-colours the track and the idle labels (used when the glass tone changes). */
    fun applyColors(track: Int, idleLabel: Int) {
        trackBg.setColor(track)
        idle = idleLabel
        if (anim?.isRunning != true) recolor()
    }

    private fun recolor() {
        items.forEachIndexed { j, t -> t.setTextColor(if (j == index) Color.WHITE else idle) }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (anim?.isRunning != true) snap()
    }

    private fun snap() {
        val t = items.getOrNull(index) ?: return
        if (t.width == 0) return
        dispL = t.left.toFloat()
        dispR = t.right.toFloat()
        placed = true
        invalidate()
    }

    override fun dispatchDraw(c: Canvas) {
        val t = items.getOrNull(index)
        if (placed && t != null) {
            rect.set(dispL, t.top.toFloat(), dispR, t.bottom.toFloat())
            // solid at rest, glassy with a bright rim only while gliding
            val moving = anim?.isRunning == true
            pill.style = Paint.Style.FILL
            pill.alpha = if (moving) 110 else 255
            c.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, pill)
            if (moving) {
                pill.style = Paint.Style.STROKE
                pill.strokeWidth = 2 * resources.displayMetrics.density
                pill.color = Color.WHITE
                c.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, pill)
                pill.color = pal.accent
                postInvalidateOnAnimation()
            }
        }
        super.dispatchDraw(c)
    }

    fun select(i: Int, notify: Boolean, animate: Boolean = notify) {
        val old = index
        index = i
        anim?.cancel()
        val target = items[i]
        if (animate && placed && target.width > 0 && old != i) {
            val sl = dispL
            val sr = dispR
            val from = items[old]
            anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 360
                interpolator = Motion.fluid
                addUpdateListener {
                    val v = it.animatedValue as Float
                    dispL = sl + (target.left - sl) * v
                    dispR = sr + (target.right - sr) * v
                    from.setTextColor(blend(Color.WHITE, idle, v.coerceIn(0f, 1f)))
                    target.setTextColor(blend(idle, Color.WHITE, v.coerceIn(0f, 1f)))
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: Animator) { recolor(); snap() }
                })
                start()
            }
        } else {
            recolor()
            snap()
        }
        if (notify) {
            performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
            onPick(i)
        }
    }
}

/** ColorOS-style switch: the thumb grows while it travels, the track fills with the accent. */
internal class OemSwitch(ctx: Context, private val accent: Int) : View(ctx) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rect = RectF()
    private var p = 0f
    private var anim: ValueAnimator? = null

    var checked = false
        private set
    var offTrack = 0x66FFFFFF
        set(v) { field = v; invalidate() }
    var onChange: ((Boolean) -> Unit)? = null

    init {
        isClickable = true
        setOnClickListener { setChecked(!checked, animate = true, notify = true) }
    }

    fun setChecked(v: Boolean, animate: Boolean, notify: Boolean) {
        if (v == checked && !notify) return
        checked = v
        anim?.cancel()
        if (animate) {
            anim = ValueAnimator.ofFloat(p, if (v) 1f else 0f).apply {
                duration = 300
                interpolator = Motion.fluid
                addUpdateListener { p = it.animatedValue as Float; invalidate() }
                start()
            }
        } else {
            p = if (v) 1f else 0f
            invalidate()
        }
        if (notify) {
            performHapticFeedback(if (v) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF)
            onChange?.invoke(v)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(context.dp(54), context.dp(32))
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        track.color = blend(offTrack, accent, p.coerceIn(0f, 1f))
        rect.set(0f, 0f, w, h)
        c.drawRoundRect(rect, h / 2, h / 2, track)
        val d = resources.displayMetrics.density
        val r = (10f + 2.5f * p) * d
        val pad = h / 2
        val cx = pad + (w - 2 * pad) * p
        c.drawCircle(cx, h / 2, r, thumb)
    }
}

/**
 * Primary "Apply" pill. Tap -> the pill shrinks to a spinner, then turns green with a tick, then grows back with
 * "Applied". Gives clear feedback instead of a toast.
 */
internal class ApplyButton(ctx: Context, private val base: Int) : View(ctx) {
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f, ctx.resources.displayMetrics)
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = ctx.dp(3).toFloat()
    }
    private val rect = RectF()
    private val glyphPath = Path()
    private val glyphPart = Path()

    var label = "Apply"
        set(v) { field = v; invalidate() }

    private var morph = 0f      // 0 = full pill, 1 = circle
    private var mix = 0f        // 0 = accent, 1 = result colour
    private var glyph = 0f      // tick / cross progress
    private var spin = 0f
    private var ok = true
    private var running = false
    private var spinAnim: ValueAnimator? = null
    private val live = ArrayList<ValueAnimator>()

    private val expand = Runnable {
        tween(1f, 0f, 160) { glyph = it }
        tween(1f, 0f, 460) { morph = it }
        label = if (ok) "Applied" else "Couldn't apply"
    }
    private val reset = Runnable {
        tween(1f, 0f, 360) { mix = it }
        label = "Apply"
        running = false
    }

    init {
        isClickable = true
        pressScale()
    }

    val isRunning: Boolean get() = running

    private fun tween(from: Float, to: Float, ms: Long, set: (Float) -> Unit) {
        val a = ValueAnimator.ofFloat(from, to).apply {
            duration = ms
            interpolator = Motion.fluid
            addUpdateListener { set(it.animatedValue as Float); invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(an: Animator) { live.removeAll { it === an } }
            })
        }
        live.add(a)
        a.start()
    }

    private fun stopAll() {
        removeCallbacks(expand)
        removeCallbacks(reset)
        spinAnim?.cancel()
        live.toList().forEach { it.cancel() }
        live.clear()
    }

    fun busy() {
        stopAll()
        running = true
        ok = true
        glyph = 0f
        tween(morph, 1f, 340) { morph = it }
        tween(mix, 0f, 200) { mix = it }
        spinAnim = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { spin = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    fun finish(success: Boolean) {
        spinAnim?.cancel()
        ok = success
        running = true
        tween(0f, 1f, 240) { mix = it }
        tween(0f, 1f, 380) { glyph = it }
        performHapticFeedback(if (success) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT)
        postDelayed(expand, 1000)
        postDelayed(reset, 2600)
    }

    /** Back to the plain "Apply" pill without a result (used when the system dialog takes over). */
    fun cancel() {
        stopAll()
        running = false
        mix = 0f
        glyph = 0f
        label = "Apply"
        tween(morph, 0f, 260) { morph = it }
    }

    override fun onDetachedFromWindow() {
        stopAll()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else context.dp(54)
        )
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val inset = (w - h) / 2f * morph
        rect.set(inset, 0f, w - inset, h)
        fillP.color = blend(base, if (ok) 0xFF2EBD7A.toInt() else 0xFFE5484D.toInt(), mix)
        c.drawRoundRect(rect, h / 2, h / 2, fillP)

        if (morph < 0.98f) {
            textP.alpha = (255 * (1f - morph).coerceIn(0f, 1f)).toInt()
            val y = h / 2f - (textP.ascent() + textP.descent()) / 2f
            c.drawText(label, w / 2f, y, textP)
        }
        val cx = w / 2f
        val cy = h / 2f
        if (running && mix < 0.5f && morph > 0.5f) {
            val r = h * 0.2f
            line.alpha = (255 * ((morph - 0.5f) * 2f).coerceIn(0f, 1f)).toInt()
            rect.set(cx - r, cy - r, cx + r, cy + r)
            c.drawArc(rect, spin, 250f, false, line)
        }
        if (glyph > 0f && morph > 0.5f) {
            val s = h * 0.17f
            glyphPath.reset()
            if (ok) {
                glyphPath.moveTo(cx - s, cy + s * 0.05f)
                glyphPath.lineTo(cx - s * 0.3f, cy + s * 0.75f)
                glyphPath.lineTo(cx + s, cy - s * 0.7f)
            } else {
                glyphPath.moveTo(cx - s * 0.8f, cy - s * 0.8f)
                glyphPath.lineTo(cx + s * 0.8f, cy + s * 0.8f)
                glyphPath.moveTo(cx + s * 0.8f, cy - s * 0.8f)
                glyphPath.lineTo(cx - s * 0.8f, cy + s * 0.8f)
            }
            val pm = PathMeasure(glyphPath, false)
            glyphPart.reset()
            if (ok) {
                pm.getSegment(0f, pm.length * glyph, glyphPart, true)
            } else {
                glyphPart.set(glyphPath)
            }
            line.alpha = (255 * glyph.coerceIn(0f, 1f)).toInt()
            c.drawPath(glyphPart, line)
        }
    }
}

/**
 * Root layer of the preview: lets a horizontal swipe start anywhere (also on top of the panel), tracks it with a
 * velocity and reports it to [listener]. Taps and vertical gestures still reach the children.
 */
internal class SwipeHost(ctx: Context) : FrameLayout(ctx) {
    interface Listener {
        fun onDragStart()
        fun onDrag(dx: Float)
        fun onRelease(dx: Float, vx: Float)
    }

    var listener: Listener? = null
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var lastDx = 0f
    private var dragging = false
    private var tracker: VelocityTracker? = null

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; dragging = false; lastDx = 0f
                tracker?.recycle()
                tracker = VelocityTracker.obtain().also { it.addMovement(e) }
            }
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(e)
                val dx = e.x - downX
                val dy = e.y - downY
                if (!dragging && abs(dx) > slop && abs(dx) > abs(dy) * 1.3f) {
                    dragging = true
                    downX = e.x          // start from zero: no jump by the slop distance
                    parent?.requestDisallowInterceptTouchEvent(true)
                    listener?.onDragStart()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragging) { tracker?.recycle(); tracker = null }
            }
        }
        return dragging
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        tracker?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_MOVE -> if (dragging) {
                lastDx = e.x - downX
                listener?.onDrag(lastDx)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    var vx = 0f
                    tracker?.let {
                        it.computeCurrentVelocity(1000, ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat())
                        vx = if (e.actionMasked == MotionEvent.ACTION_UP) it.xVelocity else 0f
                    }
                    dragging = false
                    listener?.onRelease(lastDx, vx)
                }
                tracker?.recycle()
                tracker = null
            }
        }
        return true
    }
}
