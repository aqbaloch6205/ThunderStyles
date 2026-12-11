package com.thunder.styles

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.LinearLayout

/**
 * Frosted glass over a live picture. Blurs [source] (the picture behind it) through a RenderNode with a little extra
 * colour (vibrancy), then lays a tint, a top sheen and a rim over it.
 *
 * The glass has a tone: 0 = dark glass (white content), 1 = light glass (dark content). The screen picks the tone from the
 * brightness of the picture behind the glass, so text stays readable on both bright and dark wallpapers.
 */
internal class GlassBox(ctx: Context, cornerDp: Int, private val source: View) : LinearLayout(ctx) {
    private val corner = ctx.dp(cornerDp).toFloat()
    private val node = RenderNode("glassbox").apply {
        val vivid = ColorMatrix().apply { setSaturation(1.55f) }
        setRenderEffect(
            RenderEffect.createColorFilterEffect(
                ColorMatrixColorFilter(vivid),
                RenderEffect.createBlurEffect(46f, 46f, Shader.TileMode.CLAMP)
            )
        )
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private var toneAnim: ValueAnimator? = null

    /** 0 = dark glass, 1 = light glass. */
    var tone = 0f
        private set

    /** Called every time the tone changes, so the content colours can follow. */
    var onTone: ((Float) -> Unit)? = null

    init {
        setWillNotDraw(false)
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) {
                o.setRoundRect(0, 0, v.width, v.height, corner)
            }
        }
    }

    fun toneTo(t: Float, animate: Boolean) {
        toneAnim?.cancel()
        toneAnim = null
        if (!animate || t == tone) { setToneNow(t); return }
        toneAnim = ValueAnimator.ofFloat(tone, t).apply {
            duration = 340
            interpolator = Motion.standard
            addUpdateListener { setToneNow(it.animatedValue as Float) }
            start()
        }
    }

    private fun setToneNow(t: Float) {
        tone = t
        onTone?.invoke(t)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!canvas.isHardwareAccelerated || width == 0 || height == 0) return
        node.setPosition(0, 0, width, height)
        val rec = node.beginRecording()
        try {
            rec.translate(-x, -y)
            source.draw(rec)
        } finally {
            node.endRecording()
        }
        canvas.drawRenderNode(node)

        val t = tone
        // dark glass: deep blue-black at ~60 %; light glass: milky white at ~70 %. Both are strong enough to hold the text.
        canvas.drawColor(blend(Color.argb(152, 12, 14, 24), Color.argb(178, 255, 255, 255), t))

        val w = width.toFloat()
        val h = height.toFloat()
        val d = resources.displayMetrics.density
        rect.set(0f, 0f, w, h)
        sheenPaint.shader = LinearGradient(
            0f, 0f, 0f, minOf(h * 0.55f, 44f * d),
            blend(Color.argb(44, 255, 255, 255), Color.argb(150, 255, 255, 255), t), Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, corner, corner, sheenPaint)

        rimPaint.strokeWidth = d
        rimPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                blend(Color.argb(96, 255, 255, 255), Color.argb(255, 255, 255, 255), t),
                blend(Color.argb(16, 255, 255, 255), Color.argb(120, 255, 255, 255), t),
                blend(Color.argb(40, 255, 255, 255), Color.argb(190, 255, 255, 255), t)
            ),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        rect.set(d / 2, d / 2, w - d / 2, h - d / 2)
        canvas.drawRoundRect(rect, corner - d / 2, corner - d / 2, rimPaint)
    }
}

/**
 * Static frosted look for list sections and cards (the picture behind them is the [Aurora] backdrop):
 * translucent fill, a soft top sheen, a hairline and a light rim.
 */
internal class FrostDrawable(
    ctx: Context,
    private val night: Boolean,
    radiusDp: Int,
    private val tint: Int = 0,
    private val tintAmt: Float = 0f
) : Drawable() {
    private val radius = ctx.dp(radiusDp).toFloat()
    private val d = ctx.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hair = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    init {
        val alpha = if (night) 0x1E else 0xB0
        val rgb = if (tintAmt > 0f) blend(0xFFFFFFFF.toInt(), tint or 0xFF000000.toInt(), tintAmt) else 0xFFFFFFFF.toInt()
        fill.color = (rgb and 0x00FFFFFF) or (alpha shl 24)
        hair.strokeWidth = d
        hair.color = if (night) Color.argb(0x40, 0, 0, 0) else Color.argb(0x1A, 20, 30, 60)
        rim.strokeWidth = d
    }

    override fun onBoundsChange(b: android.graphics.Rect) {
        sheen.shader = LinearGradient(
            0f, b.top.toFloat(), 0f, b.top + minOf(b.height() * 0.6f, 120f * d),
            if (night) Color.argb(0x26, 255, 255, 255) else Color.argb(0xC0, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        rim.shader = LinearGradient(
            0f, b.top.toFloat(), 0f, b.bottom.toFloat(),
            intArrayOf(
                if (night) Color.argb(0x55, 255, 255, 255) else Color.argb(0xFF, 255, 255, 255),
                if (night) Color.argb(0x10, 255, 255, 255) else Color.argb(0x80, 255, 255, 255),
                if (night) Color.argb(0x28, 255, 255, 255) else Color.argb(0xC0, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun draw(c: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val r = minOf(radius, b.width() / 2f, b.height() / 2f)
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        c.drawRoundRect(rect, r, r, fill)
        c.drawRoundRect(rect, r, r, sheen)
        rect.set(b.left + d / 2, b.top + d / 2, b.right - d / 2, b.bottom - d / 2)
        c.drawRoundRect(rect, r - d / 2, r - d / 2, hair)
        rect.set(b.left + d * 1.5f, b.top + d * 1.5f, b.right - d * 1.5f, b.bottom - d * 1.5f)
        c.drawRoundRect(rect, r - d * 1.5f, r - d * 1.5f, rim)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Soft colour glow behind the list screens: gives the frosted sections something to frost. */
internal class Aurora(ctx: Context, private val night: Boolean) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bg = Pal(night).bg
    private var blobs: Array<RadialGradient> = emptyArray()

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w == 0 || h == 0) return
        fun glow(cx: Float, cy: Float, r: Float, rgb: Int, a: Int) =
            RadialGradient(cx, cy, r, (rgb and 0x00FFFFFF) or (a shl 24), rgb and 0x00FFFFFF, Shader.TileMode.CLAMP)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val k = if (night) 1f else 0.85f
        blobs = arrayOf(
            glow(wf * 0.08f, hf * 0.05f, wf * 0.95f, 0x4C6EF5, if (night) 0x55 else 0x50),
            glow(wf * 1.00f, hf * 0.38f, wf * 0.85f, 0x9B6BFF, (0x3C * k).toInt()),
            glow(wf * 0.10f, hf * 0.78f, wf * 0.90f, 0x38BDF8, (0x34 * k).toInt()),
            glow(wf * 0.95f, hf * 1.02f, wf * 0.80f, 0xFF7AA8, (0x2C * k).toInt())
        )
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(bg)
        for (g in blobs) {
            paint.shader = g
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }
}
