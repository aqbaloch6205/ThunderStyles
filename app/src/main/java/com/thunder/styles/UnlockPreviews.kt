package com.thunder.styles

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import kotlin.math.hypot
import kotlin.math.max

/** A tile preview that loops by itself while it is on screen. */
internal interface Loop {
    fun start()
    fun stop()
    fun replay()
}

private const val PREVIEW_SCALE = 0.28f
private const val SETTLE_LOOP_MS = 2600L
private const val SETTLE_LOCKED_MS = 450f
private const val SETTLE_SCRIM_MS = 240f
private const val SETTLE_PREVIEW_SCALE = 0.35f
private val ICON_COLORS = intArrayOf(
    Color.rgb(255, 255, 255), Color.rgb(255, 196, 92), Color.rgb(120, 214, 140),
    Color.rgb(110, 170, 255), Color.rgb(255, 128, 128), Color.rgb(190, 150, 255)
)

/**
 * A little dark lock screen with the sensor dot near the bottom; the unlock effect plays from it, rests and loops.
 * Water has no backdrop to refract here, so it is drawn as soft rings. Random shows another style on every loop.
 */
internal class UnlockPreview(ctx: Context, private val style: Int) : View(ctx), Loop {
    private val density = resources.displayMetrics.density
    private val agsl: RuntimeShader? = if (style == UnlockStyle.WATER || style == UnlockStyle.OFF) null else RuntimeShader(UnlockStyle.SOURCE)
    private val paint = Paint().also { p -> agsl?.let { p.shader = it } }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE }
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.FILL }
    private val sensor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        color = Color.argb(150, 255, 255, 255)
        strokeWidth = 1.4f * density
    }
    private val visRect = Rect()
    private var anim: ValueAnimator? = null
    private var t = 0f
    private var lastFraction = 1f
    private var dyn = UnlockStyle.AURA

    init {
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, 12f * density)
        }
        clipToOutline = true
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.rgb(16, 20, 40), Color.rgb(52, 34, 84)))
    }

    override fun start() {
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 3000L
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { frame(it.animatedFraction) }
            start()
        }
    }

    override fun replay() {
        anim?.currentPlayTime = 0L
    }

    override fun stop() {
        anim?.cancel()
        anim = null
    }

    private fun frame(f: Float) {
        if (!isShown || !getLocalVisibleRect(visRect)) return
        if (f < lastFraction && style == UnlockStyle.RANDOM) dyn = UnlockStyle.randomStyle(dyn)
        lastFraction = f
        t = (f / 0.72f).coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val ox = w / 2f
        val oy = h * 0.80f
        val eff = if (style == UnlockStyle.RANDOM) dyn else style
        if (eff == UnlockStyle.OFF) {
            // "Off": a still lock screen, the sensor dot crossed out
            canvas.drawLine(ox - 8f * density, oy + 8f * density, ox + 8f * density, oy - 8f * density, sensor)
        } else if (t < 1f) {
            if (eff == UnlockStyle.WATER) {
                drawWater(canvas, w, h, ox, oy)
            } else {
                // Random starts with a shader-less tile: build the shader lazily
                val sh = agsl ?: randomShader
                sh.setFloatUniform(UnlockStyle.RESOLUTION, w, h)
                sh.setFloatUniform(UnlockStyle.ORIGIN, ox, oy)
                sh.setFloatUniform(UnlockStyle.PROGRESS, t)
                sh.setFloatUniform(UnlockStyle.STRENGTH, 1f)
                sh.setFloatUniform(UnlockStyle.STYLE, eff.toFloat())
                sh.setFloatUniform(UnlockStyle.DENSITY, density * PREVIEW_SCALE)
                paint.shader = sh
                canvas.drawPaint(paint)
            }
        }
        canvas.drawCircle(ox, oy, 5f * density, sensor)
    }

    private val randomShader: RuntimeShader by lazy { RuntimeShader(UnlockStyle.SOURCE) }

    private fun drawWater(canvas: Canvas, w: Float, h: Float, ox: Float, oy: Float) {
        val maxR = hypot(max(ox, w - ox), max(oy, h - oy))
        val e = 1f - (1f - t) * (1f - t) * (1f - t)
        val fade = (1f - t).coerceIn(0f, 1f)
        val r = e * maxR
        disc.color = Color.argb((46f * fade).toInt(), 190, 225, 255)
        canvas.drawCircle(ox, oy, r, disc)
        ring.strokeWidth = 2.2f * density
        ring.color = Color.argb((210f * fade).toInt(), 215, 240, 255)
        canvas.drawCircle(ox, oy, r, ring)
        ring.strokeWidth = 1.2f * density
        ring.color = Color.argb((120f * fade).toInt(), 190, 225, 255)
        canvas.drawCircle(ox, oy, r * 0.82f, ring)
        canvas.drawCircle(ox, oy, r * 0.64f, ring)
    }
}

/**
 * A little home screen (4 x 4 icons and a dock) under a dark lock screen that lifts away; the icons then do what the
 * launcher does to the real ones. Loops; Random changes style on every loop.
 */
internal class SettlePreview(ctx: Context, private val style: Int) : View(ctx), Loop {
    private val density = resources.displayMetrics.density
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(52, 255, 255, 255) }
    private val scrim = Paint().apply { color = Color.rgb(10, 12, 24) }
    private val sensor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        color = Color.argb(150, 255, 255, 255)
        strokeWidth = 1.4f * density
    }
    private val rect = RectF()
    private val visRect = Rect()
    private val icon = UnlockSettle.Icon()
    private var anim: ValueAnimator? = null
    private var ms = UnlockSettle.TOTAL_MS.toFloat()
    private var lastFraction = 1f
    private var dyn = UnlockSettle.ZOOM

    init {
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, 12f * density)
        }
        clipToOutline = true
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.rgb(38, 92, 130), Color.rgb(64, 48, 120)))
    }

    override fun start() {
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SETTLE_LOOP_MS
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { frame(it.animatedFraction) }
            start()
        }
    }

    override fun replay() {
        anim?.currentPlayTime = 0L
    }

    override fun stop() {
        anim?.cancel()
        anim = null
    }

    private fun frame(f: Float) {
        if (!isShown || !getLocalVisibleRect(visRect)) return
        if (f < lastFraction && style == UnlockSettle.RANDOM) dyn = UnlockSettle.randomStyle(dyn)
        lastFraction = f
        ms = f * SETTLE_LOOP_MS - SETTLE_LOCKED_MS
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val eff = if (style == UnlockSettle.RANDOM) dyn else style
        val t = max(ms, 0f)
        val moving = eff != UnlockSettle.OFF

        val pad = w * 0.10f
        val cell = (w - 2f * pad) / 4f
        val size = cell * 0.62f
        val corner = size * 0.28f
        val top = h * 0.12f
        val dockY = h * 0.86f

        canvas.save()
        val ps = if (moving) UnlockSettle.pageScale(eff, t, 1f) else 1f
        canvas.scale(ps, ps, w / 2f, h / 2f)
        rect.set(pad * 0.6f, dockY - cell * 0.5f, w - pad * 0.6f, dockY + cell * 0.5f)
        canvas.drawRoundRect(rect, cell * 0.32f, cell * 0.32f, dockPaint)
        for (i in 0 until 20) {
            val r = i / 4
            val c = i % 4
            val cx = pad + cell * (c + 0.5f)
            val cy = if (r < 4) top + cell * 1.05f * (r + 0.5f) else dockY
            if (moving) {
                UnlockSettle.icon(
                    eff, t, UnlockSettle.order(eff, cx, cy, w, h), 1f,
                    ((cx - w / 2f) / (w / 2f)).coerceIn(-1f, 1f), ((cy - h / 2f) / (h / 2f)).coerceIn(-1f, 1f), icon
                )
            } else {
                icon.scale = 1f; icon.alpha = 1f; icon.ty = 0f; icon.tx = 0f; icon.rot = 0f
            }
            val half = size * icon.scale / 2f
            val x = cx + icon.tx * density * SETTLE_PREVIEW_SCALE
            val y = cy + icon.ty * density * SETTLE_PREVIEW_SCALE
            val col = ICON_COLORS[(i * 7) % ICON_COLORS.size]
            iconPaint.color = Color.argb((255f * icon.alpha).toInt(), Color.red(col), Color.green(col), Color.blue(col))
            rect.set(x - half, y - half, x + half, y + half)
            canvas.save()
            canvas.rotate(icon.rot, x, y)
            canvas.drawRoundRect(rect, corner * icon.scale, corner * icon.scale, iconPaint)
            canvas.restore()
        }
        canvas.restore()

        val lock = if (ms < 0f) 1f else (1f - ms / SETTLE_SCRIM_MS).coerceIn(0f, 1f)
        if (lock > 0f) {
            scrim.alpha = (235f * lock).toInt()
            canvas.drawRect(0f, 0f, w, h, scrim)
            sensor.alpha = (150f * lock).toInt()
            canvas.drawCircle(w / 2f, h * 0.80f, 5f * density, sensor)
        }
    }
}
