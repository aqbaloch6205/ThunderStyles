package com.thunder.styles

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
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
import kotlin.math.min

/**
 * Glass segments, a port of Lock Styles' LiquidTabs: a soft pill marks the selection (accent label). Hold or drag it and
 * it swells into a clear glass bubble that refracts the magnified labels; it stretches with speed, the whole bar
 * grows a little and rubber-bands at the ends.
 */
internal class Segment(
    ctx: Context,
    labels: List<String>,
    private val pal: Pal,
    fill: Boolean = true,
    track: Int = pal.chip,
    private val onPick: (Int) -> Unit
) : LinearLayout(ctx) {
    private val d = resources.displayMetrics.density
    private val items = ArrayList<TextView>()
    private val trackBg = ctx.rounded(track, 100)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillRect = RectF()
    private val lens = LiquidLens()
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private val n = labels.size
    private val phys = DampedDrag(this, 0f, 0f, (n - 1).coerceAtLeast(1).toFloat(), 78f / 56f)
    private val offset = Spring1(0f, 300f, 1f)
    private val ease = android.view.animation.PathInterpolator(0f, 0f, 0.58f, 1f)
    private var idle = pal.sub
    private var downX = 0f
    private var lastX = 0f
    private var dragging = false
    private var grabbed = false

    var index: Int = 0
        private set

    init {
        orientation = HORIZONTAL
        background = trackBg
        setWillNotDraw(false)
        clipChildren = false
        setPadding(ctx.dp(3), ctx.dp(3), ctx.dp(3), ctx.dp(3))
        labels.forEach { s ->
            val t = TextView(ctx).apply {
                text = s
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
                setSingleLine()
                gravity = Gravity.CENTER
                minHeight = ctx.dp(38)
                setPadding(ctx.dp(16), 0, ctx.dp(16), 0)
            }
            if (fill) addView(t, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            else addView(t, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            items.add(t)
        }
        phys.add(offset)
        phys.onFrame = { frame() }
        paintLabels()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // the bubble and the grown bar are bigger than the row: parents must not clip them
        var v: android.view.ViewParent? = parent
        repeat(3) { (v as? android.view.ViewGroup)?.clipChildren = false; v = v?.parent }
    }

    override fun onDetachedFromWindow() {
        phys.stop()
        super.onDetachedFromWindow()
    }

    /** Re-colours the track and the idle labels (used when the glass tone changes). */
    fun applyColors(track: Int, idleLabel: Int) {
        trackBg.setColor(track)
        idle = idleLabel
        paintLabels()
        invalidate()
    }

    // light idle labels mean the glass is dark (the preview panel switches tone with the picture)
    private fun onDark() = Color.luminance(idle) > 0.5f

    private fun labelAccent() = if (onDark()) blend(pal.accent, Color.WHITE, 0.45f) else pal.accent

    private fun paintLabels() {
        items.forEachIndexed { i, t ->
            val near = (1f - abs(phys.value - i)).coerceIn(0f, 1f)
            t.setTextColor(blend(idle, labelAccent(), near))
        }
    }

    private fun frame() {
        val w = width.coerceAtLeast(1).toFloat()
        val grow = 1f + (16 * d / w) * phys.press
        scaleX = grow
        scaleY = grow
        val frac = (offset.value / w).coerceIn(-1f, 1f)
        translationX = 4 * d * Math.signum(frac) * ease.getInterpolation(abs(frac))
        paintLabels()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        invalidate()
    }

    private fun pill(out: RectF) {
        val v = phys.value.coerceIn(0f, (n - 1).toFloat())
        val i0 = kotlin.math.floor(v).toInt().coerceIn(0, n - 1)
        val i1 = min(i0 + 1, n - 1)
        val f = v - i0
        val a = items[i0]
        val b = items[i1]
        val l = a.left + (b.left - a.left) * f
        val r = a.right + (b.right - a.right) * f
        val t = a.top.toFloat()
        val bt = a.bottom.toFloat()
        val vel = phys.velocity / 10f
        val sx = phys.scaleX / (1f - (vel * 0.75f).coerceIn(-0.2f, 0.2f))
        val sy = phys.scaleY * (1f - (vel * 0.25f).coerceIn(-0.2f, 0.2f))
        val cx = (l + r) / 2
        val cy = (t + bt) / 2
        out.set(cx - (r - l) * sx / 2, cy - (bt - t) * sy / 2, cx + (r - l) * sx / 2, cy + (bt - t) * sy / 2)
    }

    override fun dispatchDraw(c: Canvas) {
        if (n == 0 || items[0].width == 0) return super.dispatchDraw(c)
        pill(pillRect)
        val press = phys.press
        val h = pillRect.height()
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = if (onDark()) Color.argb((255 * 0.12f * (1f - press)).toInt(), 255, 255, 255)
        else Color.argb((255 * 0.08f * (1f - press)).toInt(), 0, 0, 0)
        c.drawRoundRect(pillRect, h / 2, h / 2, paint)
        val bubble = press > 0.02f
        if (bubble) {
            c.save()
            lens.cut(c, pillRect)
            super.dispatchDraw(c)
            c.restore()
            val sc = 1f + 0.2f * press
            lens.draw(c, pillRect, 10 * d * press, 14 * d * press, true) { cv ->
                items.forEach { t ->
                    labelPaint.set(t.paint)
                    labelPaint.color = labelAccent()
                    labelPaint.textAlign = Paint.Align.CENTER
                    val cx = t.left + t.width / 2f
                    val cy = t.top + t.height / 2f
                    cv.save()
                    cv.scale(sc, sc, cx, cy)
                    cv.drawText(t.text.toString(), cx, cy - (labelPaint.ascent() + labelPaint.descent()) / 2, labelPaint)
                    cv.restore()
                }
            }
            paint.color = Color.argb((255 * 0.03f * press).toInt(), 0, 0, 0)
            c.drawRoundRect(pillRect, h / 2, h / 2, paint)
            c.rim(pillRect, press, paint, d)
            c.innerShadow(pillRect, 8 * d * press, press, paint)
        } else {
            super.dispatchDraw(c)
        }
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = true

    private fun itemAt(x: Float): Int {
        items.forEachIndexed { i, t -> if (x < t.right) return i }
        return n - 1
    }

    private fun commit(t: Int) {
        if (t == index) return
        index = t
        performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        onPick(t)
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; lastX = e.x; dragging = false
                parent?.requestDisallowInterceptTouchEvent(true)
                pill(pillRect)
                grabbed = pillRect.contains(e.x, e.y)
                if (grabbed) phys.press()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(e.x - downX) > slop) dragging = true
                if (dragging && grabbed) {
                    val tw = ((width - paddingLeft - paddingRight).toFloat() / n).coerceAtLeast(1f)
                    phys.setTarget(phys.target + (e.x - lastX) / tw)
                    offset.snap(offset.value + (e.x - lastX))
                    phys.kick()
                }
                lastX = e.x
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                offset.target = 0f
                val up = e.actionMasked == MotionEvent.ACTION_UP
                if (grabbed) {
                    val t = if (dragging) Math.round(phys.target).coerceIn(0, n - 1) else index
                    phys.setTarget(t.toFloat())
                    phys.release()
                    if (up) commit(t)
                } else if (up) {
                    val t = itemAt(e.x)
                    phys.animateTo(t.toFloat())
                    commit(t)
                }
                phys.kick()
                grabbed = false
                dragging = false
            }
        }
        return true
    }

    fun select(i: Int, notify: Boolean, animate: Boolean = notify) {
        index = i
        if (animate && items[0].width > 0) phys.animateTo(i.toFloat()) else phys.snap(i.toFloat())
        paintLabels()
        if (notify) {
            performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
            onPick(i)
        }
    }
}

/**
 * Glass toggle, a port of Lock Styles' LiquidToggle: capsule track (accent when on), white capsule thumb. Held or
 * dragged, the thumb swells 1.5x into clear glass that refracts a small copy of the track; it squashes with speed.
 */
internal class OemSwitch(ctx: Context, private val accent: Int) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val track = RectF()
    private val knob = RectF()
    private val lens = LiquidLens()
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private val phys = DampedDrag(this, 0f, 0f, 1f, 1.5f)
    private var fraction = 0f
    private var downX = 0f
    private var lastX = 0f
    private var dragged = false

    var checked = false
        private set
    var offTrack = 0x66FFFFFF
        set(v) { field = v; invalidate() }
    var onChange: ((Boolean) -> Unit)? = null

    init { isClickable = true }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        var v: android.view.ViewParent? = parent
        repeat(3) { (v as? android.view.ViewGroup)?.clipChildren = false; v = v?.parent }
    }

    override fun onDetachedFromWindow() {
        phys.stop()
        super.onDetachedFromWindow()
    }

    fun setChecked(v: Boolean, animate: Boolean, notify: Boolean) {
        val changed = v != checked
        checked = v
        fraction = if (v) 1f else 0f
        if (animate) phys.animateTo(fraction) else phys.snap(fraction)
        if (notify && changed) {
            performHapticFeedback(if (v) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF)
            onChange?.invoke(v)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(context.dp(64), context.dp(28))
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; lastX = e.x; dragged = false
                parent?.requestDisallowInterceptTouchEvent(true)
                phys.press()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragged && abs(e.x - downX) > slop) dragged = true
                if (dragged) {
                    fraction = (fraction + (e.x - lastX) / (20 * d)).coerceIn(0f, 1f)
                    phys.setTarget(fraction)
                }
                lastX = e.x
            }
            MotionEvent.ACTION_UP -> {
                val want = if (dragged) fraction >= 0.5f else !checked
                fraction = if (want) 1f else 0f
                phys.setTarget(fraction)
                phys.release()
                if (want != checked) {
                    checked = want
                    performHapticFeedback(if (want) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF)
                    onChange?.invoke(want)
                }
                if (!dragged) performClick()
            }
            MotionEvent.ACTION_CANCEL -> {
                fraction = if (checked) 1f else 0f
                phys.setTarget(fraction)
                phys.release()
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        track.set(0f, 0f, w, h)
        val prog = phys.progress.coerceIn(0f, 1f)
        val press = phys.press
        val color = blend(offTrack, accent, prog)
        val drawTrack = { cv: Canvas ->
            paint.style = Paint.Style.FILL
            paint.shader = null
            paint.color = color
            cv.drawRoundRect(track, h / 2, h / 2, paint)
        }
        val vel = phys.velocity / 50f
        val sx = phys.scaleX / (1f - (vel * 0.75f).coerceIn(-0.2f, 0.2f))
        val sy = phys.scaleY * (1f - (vel * 0.25f).coerceIn(-0.2f, 0.2f))
        val cx = 2 * d + 20 * d * prog + 20 * d
        val kw = 40 * d * sx
        val kh = 24 * d * sy
        knob.set(cx - kw / 2, h / 2 - kh / 2, cx + kw / 2, h / 2 + kh / 2)
        val bubble = press > 0.02f
        if (bubble) {
            c.save()
            lens.cut(c, knob)
            drawTrack(c)
            c.restore()
            val tsx = 2f / 3f + (0.75f - 2f / 3f) * press
            val tsy = 0.75f * press
            lens.draw(c, knob, 5 * d * press, 10 * d * press, true) { cv ->
                cv.save()
                cv.scale(tsx, tsy, knob.centerX(), knob.centerY())
                drawTrack(cv)
                cv.restore()
            }
        } else {
            drawTrack(c)
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.argb((255 * (1f - press)).toInt().coerceIn(0, 255), 255, 255, 255)
        paint.setShadowLayer(4 * d, 0f, 1.5f * d, 0x0D000000)
        c.drawRoundRect(knob, kh / 2, kh / 2, paint)
        paint.clearShadowLayer()
        c.rim(knob, press, paint, d)
        c.innerShadow(knob, 4 * d * press, press, paint)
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
        fillP.style = Paint.Style.FILL
        val tone = blend(base, if (ok) 0xFF2EBD7A.toInt() else 0xFFE5484D.toInt(), mix)
        fillP.shader = null
        fillP.color = (tone and 0x00FFFFFF) or 0xE6000000.toInt()
        fillP.setShadowLayer(8 * resources.displayMetrics.density, 0f, 3 * resources.displayMetrics.density, (tone and 0x00FFFFFF) or 0x40000000)
        c.drawRoundRect(rect, h / 2, h / 2, fillP)
        fillP.clearShadowLayer()
        // glass: soft sheen from the top and a bright rim, like the Lock Styles buttons
        fillP.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0x55FFFFFF, 0x0CFFFFFF, 0x22FFFFFF), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, h / 2, h / 2, fillP)
        fillP.shader = null
        c.glass(rect, fillP, 0, resources.displayMetrics.density)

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
